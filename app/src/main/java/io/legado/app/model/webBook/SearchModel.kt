package io.legado.app.model.webBook

import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.data.entities.SearchBook
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.search.SearchScope
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.mapParallelSafe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import splitties.init.appCtx
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

class SearchModel(private val scope: CoroutineScope, private val callBack: CallBack) {
    val threadCount = AppConfig.threadCount
    private var searchPool: ExecutorCoroutineDispatcher? = null
    private var mSearchId = 0L
    // 页码游标：按已成功取页数推进，派发时不占页；失败重试不推高页号（Q-179 N1）。
    private val pageCursor = SearchPageCursor()
    private var searchKey: String = ""
    private var bookSourceParts = emptyList<BookSourcePart>()
    private var searchBooks = arrayListOf<SearchBook>()
    private val pageOwner = SearchPageOwner()
    private var workingState = MutableStateFlow(true)
    private val activeProgress = AtomicReference<SearchProgressReporter?>()


    private fun initSearchPool() {
        searchPool?.close()
        searchPool = Executors
            .newFixedThreadPool(min(threadCount, AppConst.MAX_THREAD)).asCoroutineDispatcher()
    }

    fun search(searchId: Long, key: String) {
        synchronized(pageOwner) {
            if (searchId == mSearchId && pageOwner.isRunning()) return
            if (searchId != mSearchId) {
                if (key.isEmpty()) {
                    return
                }
                searchKey = key
                if (mSearchId != 0L) {
                    close()
                }
                searchBooks.clear()
                bookSourceParts = callBack.getSearchScope().getBookSourceParts()
                if (bookSourceParts.isEmpty()) {
                    callBack.onSearchCancel(NoStackTraceException("启用书源为空"))
                    return
                }
                mSearchId = searchId
                pageCursor.reset()
                initSearchPool()
            }
            // 同 id 续页 / 失败重试：派发时不推高页号，待取页由游标当前值决定；
            // 本页成功收口后游标才前进，失败重试再次取同一页（Q-179 N1）。
            startSearch()
        }
    }

    private fun startSearch() {
        val precision = appCtx.getPrefBoolean(PreferKey.precisionSearch)
        var hasMore = false
        val sourceParts = bookSourceParts
        val key = searchKey
        val page = pageCursor.currentPage()
        val progress = SearchProgressReporter(sourceParts.size, callBack::onSearchProgress)
        activeProgress.getAndSet(progress)?.cancel()
        val job = scope.launch(searchPool!!, start = CoroutineStart.LAZY) {
            flow {
                for (bs in sourceParts) {
                    val source = bs.getBookSource()
                    if (source == null) {
                        if (currentCoroutineContext().isActive) {
                            progress.completeOne()
                        }
                    } else {
                        emit(source)
                    }
                    workingState.first { it }
                }
            }.onStart {
                progress.start(callBack::onSearchStart)
            }.mapParallelSafe(threadCount) {
                try {
                    withTimeout(30000L) {
                        WebBook.searchBookAwait(
                            it, key, page,
                            filter = { name, author, kind ->
                                !precision || name.contains(key) ||
                                        author.contains(key) ||
                                        kind?.contains(key) == true
                            })
                    }
                } finally {
                    if (currentCoroutineContext().isActive) {
                        progress.completeOne()
                    }
                }
            }.onEach { items ->
                for (book in items) {
                    book.releaseHtmlData()
                }
                hasMore = hasMore || items.isNotEmpty()
                appDb.searchBookDao.insert(*items.toTypedArray())
                mergeItems(items, precision, key)
                currentCoroutineContext().ensureActive()
                callBack.onSearchSuccess(searchBooks)
            }.onCompletion { error ->
                val context = currentCoroutineContext()
                pageOwner.complete(context[Job]) {
                    when {
                        error == null -> {
                            // 本页正常收口才算取页成功：游标前进到下一页。失败 / 取消分支不前进，
                            // 同 id 重试再次取当前页，不跳过失败页（Q-179 N1）。
                            pageCursor.markSuccess()
                            progress.finish {
                                callBack.onSearchFinish(searchBooks.isEmpty(), hasMore)
                            }
                        }
                        context.isActive -> progress.finish {
                            callBack.onSearchCancel()
                        }
                        else -> progress.cancel()
                    }
                    activeProgress.compareAndSet(progress, null)
                }
            }.catch {
                AppLog.put("书源搜索出错\n${it.localizedMessage}", it)
            }.collect()
        }
        check(pageOwner.register(job))
        job.start()
    }

    private suspend fun mergeItems(newDataS: List<SearchBook>, precision: Boolean, key: String) {
        if (newDataS.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            // 归并口径（分桶 / 去重键 / 排序 / 精度取舍）与既有实现等价；哈希索引只换内层线性比对。
            searchBooks = ArrayList(mergeSearchBooks(searchBooks, newDataS, precision, key))
            currentCoroutineContext().ensureActive()
        }
    }

    fun pause() {
        workingState.value = false
    }

    fun resume() {
        workingState.value = true
    }

    fun cancelSearch() {
        close()
        callBack.onSearchCancel()
    }

    fun close() {
        synchronized(pageOwner) {
            activeProgress.getAndSet(null)?.cancel()
            pageOwner.cancel()?.cancel()
            searchPool?.close()
            searchPool = null
            mSearchId = 0L
            pageCursor.reset()
        }
    }

    interface CallBack {
        fun getSearchScope(): SearchScope
        fun onSearchStart()
        fun onSearchProgress(searched: Int, total: Int)
        fun onSearchSuccess(searchBooks: List<SearchBook>)
        fun onSearchFinish(isEmpty: Boolean, hasMore: Boolean)
        fun onSearchCancel(exception: Throwable? = null)
    }

}

/**
 * 搜索结果归并（纯 JVM 可测）：分桶 / 去重 / 排序口径与既有双重归并等价。
 *
 * 口径：
 *  - 分桶顺序：书名或作者全等 → 标签含键 → 书名或作者含键 → 其余；
 *  - 去重只在同桶内按「书名 + 作者」匹配，跨桶同名不合并（沿用旧行为）；
 *  - 命中已有条目时把新条目来源并入既有条目，新条目不入表；未命中追加到桶尾；
 *  - 精确模式（precision）下「其余」桶的新条目直接丢弃；
 *  - 前三个桶按来源数降序，其余桶保持入序；拼接顺序 equal → tags → contains → other。
 */
internal fun mergeSearchBooks(
    existing: List<SearchBook>,
    incoming: List<SearchBook>,
    precision: Boolean,
    key: String,
): List<SearchBook> {
    val equalData = ArrayList<SearchBook>()
    val tagsData = ArrayList<SearchBook>()
    val containsData = ArrayList<SearchBook>()
    val otherData = ArrayList<SearchBook>()
    val equalIndex = HashMap<String, SearchBook>()
    val tagsIndex = HashMap<String, SearchBook>()
    val containsIndex = HashMap<String, SearchBook>()
    val otherIndex = HashMap<String, SearchBook>()

    fun bucketOf(book: SearchBook, dropOther: Boolean): Pair<ArrayList<SearchBook>, HashMap<String, SearchBook>>? = when {
        book.name == key || book.author == key -> equalData to equalIndex
        book.kind?.contains(key) == true -> tagsData to tagsIndex
        book.name.contains(key) || book.author.contains(key) -> containsData to containsIndex
        else -> if (dropOther) null else otherData to otherIndex
    }

    existing.forEach { book ->
        // 既有条目始终入桶（不做 other 丢弃）：保留为既有条目自身的合并落点；
        // 但精确模式下 other 桶整体不并入返回结果（出口处 if (!precision) 统一过滤）。
        val (bucket, index) = bucketOf(book, dropOther = false) ?: return@forEach
        bucket.add(book)
        // 既有重复只记首条为合并落点；后续同名不覆盖索引，避免新来源并到后出现有条目。
        index.putIfAbsent(bookDedupKey(book), book)
    }
    incoming.forEach { book ->
        val (bucket, index) = bucketOf(book, dropOther = precision) ?: return@forEach
        val dedupKey = bookDedupKey(book)
        val hit = index[dedupKey]
        if (hit == null) {
            bucket.add(book)
            index[dedupKey] = book
        } else {
            hit.addOrigin(book.origin)
        }
    }

    equalData.sortByDescending { it.origins.size }
    val result = ArrayList<SearchBook>(
        equalData.size + tagsData.size + containsData.size + otherData.size,
    )
    result.addAll(equalData)
    result.addAll(tagsData.sortedByDescending { it.origins.size })
    result.addAll(containsData.sortedByDescending { it.origins.size })
    if (!precision) {
        result.addAll(otherData)
    }
    return result
}

/** 去重键：书名 / 作者内可能出现普通分隔符，用不可见控制符拼接避免键碰撞。 */
private fun bookDedupKey(book: SearchBook): String = book.name + '\u0000' + book.author

internal class SearchPageOwner {
    private var owner: Job? = null

    @Synchronized
    fun isRunning(): Boolean = owner != null

    @Synchronized
    fun register(job: Job): Boolean {
        if (owner != null) return false
        owner = job
        return true
    }

    @Synchronized
    fun complete(job: Job?, onComplete: () -> Unit): Boolean {
        if (job == null || owner !== job) return false
        owner = null
        onComplete()
        return true
    }

    @Synchronized
    fun cancel(): Job? {
        val job = owner
        owner = null
        return job
    }
}

internal class SearchProgressReporter(
    total: Int,
    private val onProgress: (searched: Int, total: Int) -> Unit,
) {
    private val total = total.coerceAtLeast(0)
    private var completed = 0
    private var active = true
    private var started = false

    @Synchronized
    fun start(onStart: () -> Unit = {}) {
        if (!active || started) return
        started = true
        onStart()
        onProgress(0, total)
    }

    @Synchronized
    fun completeOne() {
        if (!active || !started || completed >= total) return
        completed++
        onProgress(completed, total)
    }

    @Synchronized
    fun finish(onFinish: () -> Unit) {
        if (!active || !started) return
        active = false
        onFinish()
    }

    @Synchronized
    fun cancel() {
        active = false
    }
}
