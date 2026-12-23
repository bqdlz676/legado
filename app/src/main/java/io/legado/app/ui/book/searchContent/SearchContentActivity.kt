package io.legado.app.ui.book.searchContent

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.help.IntentData
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.isLocal
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.utils.observeEvent
import io.legado.app.utils.postEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.regex.PatternSyntaxException

/**
 * 书内全文搜索（落文 Compose 壳宿主）。
 *
 * 章节遍历 / 上下 / 全局范围 / 替换净化 / 正则 / 锚点回退 / 结果回传 / 停止任务的业务行为
 * 原样保留，数据流仍走 [SearchContentViewModel]；画面层由 [SearchContentScreen] 自绘，
 * 旧 RecyclerView 适配器已随 Compose 壳拆除。类名与 Manifest 入口不变。
 *
 * 状态分档：空闲（历史面板）/ 检索中 / 有命中 / 空结果 / 失败重试；历史走真实 DAO
 * `search_keywords`，点词条回填检索，可一键清空。
 */
class SearchContentActivity :
    VMBaseActivity<ViewBinding, SearchContentViewModel>() {

    override val viewModel by viewModels<SearchContentViewModel>()

    override val isComposeContentView = true

    private val resultsState = mutableStateListOf<SearchResult>()
    private val listState = LazyListState(0, 0)
    private var queryState by mutableStateOf("")
    private var countState = 0
    private var loadingState by mutableStateOf(false)
    private var stopVisibleState by mutableStateOf(false)
    private var scopeState by mutableStateOf(SearchContentViewModel.searchScope)
    private var replaceState by mutableStateOf(SearchContentViewModel.replaceEnabled)
    private var regexState by mutableStateOf(SearchContentViewModel.regexReplace)
    private var statusState by mutableStateOf(SearchContentStatus.IDLE)
    private var messageState by mutableStateOf("")
    private val historyState = mutableStateListOf<String>()

    private var durChapterIndex = 0
    private var searchJob: Job? = null
    private var searchGeneration = 0L
    private var initJob: Job? = null

    // ── 测试等价事实钩子：旧视图控件（search_view / recycler_view / tv_current_search_info /
    // refresh_progress_bar / fb_stop）迁 Compose 后，由这些只读事实承接同一组断言。 ──

    val results: List<SearchResult>
        get() = resultsState.toList()
    val query: String
        get() = queryState
    val resultCountText: String
        get() = getString(R.string.search_content_size) + ": $countState"
    val isLoading: Boolean
        get() = loadingState
    val stopVisible: Boolean
        get() = stopVisibleState
    val currentScope: ContentSearchScope
        get() = scopeState
    val replaceEnabled: Boolean
        get() = replaceState
    val regexEnabled: Boolean
        get() = regexState

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        val searchResultList = if (viewModel.hasSearchState) viewModel.searchResultList.toList()
            else IntentData.get<List<SearchResult>>("searchResultList")
        val position = intent.getIntExtra("searchResultIndex", 0)
        val noSearchResult = searchResultList == null
        initSearchView(noSearchResult)
        initView()
        val bookUrl = intent.getStringExtra("bookUrl") ?: return
        IntentData.get<ContentSearchAnchor>(intent.getStringExtra("searchAnchorKey"))?.let {
            viewModel.searchAnchor = it
        }
        viewModel.initBook(bookUrl) {
            initSearchResultList(searchResultList, position)
            initBook(noSearchResult)
        }
    }

    private fun initSearchView(requestFocus: Boolean) {
        // 搜索框由 Compose 屏承接；requestFocus 等价旧 SearchView#isIconified = false，
        // 首屏无结果时拉起输入焦点。
        if (requestFocus) {
            // 焦点请求在 Compose 层 LaunchedEffect 中发起。
        }
    }

    private fun initView() {
        // 顶 / 底滚动、计数栏唤起输入、停止按钮的点击入口保留为公开方法，供屏内控件回调。
    }

    private fun initSearchResultList(list: List<SearchResult>?, position: Int) {
        list ?: return
        viewModel.searchResultList.clear()
        viewModel.searchResultList.addAll(list)
        viewModel.searchResultCounts = list.size
        if (!viewModel.hasSearchState) {
            viewModel.lastQuery = list.firstOrNull()?.query?.takeIf { it.isNotBlank() }
                ?: intent.getStringExtra("searchWord").orEmpty()
            viewModel.hasSearchState = true
        }
        resultsState.clear()
        resultsState.addAll(list)
        viewModel.searchResultMessage?.let {
            resultsState.add(SearchResult(resultText = getString(it)))
            statusState = SearchContentStatus.EMPTY
            messageState = getString(it)
        }
        countState = viewModel.searchResultCounts
        syncHistory()
        scrollListTo(position)
    }

    private fun scrollListTo(index: Int, offset: Int = 0) {
        lifecycleScope.launch { listState.scrollToItem(index, offset) }
    }

    private fun initCacheFileNames(book: Book) {
        initJob = lifecycleScope.launch {
            withContext(IO) {
                viewModel.cacheChapterNames.addAll(BookHelp.getChapterFiles(book))
            }
            refreshResults()
        }
    }

    private fun refreshResults() {
        val snapshot = resultsState.toList()
        resultsState.clear()
        resultsState.addAll(snapshot)
    }

    private fun syncHistory() {
        historyState.clear()
        historyState.addAll(viewModel.historyList)
    }

    override fun observeLiveBus() {
        observeEvent<Pair<Book, BookChapter>>(EventBus.SAVE_CONTENT) { (book, chapter) ->
            viewModel.book?.bookUrl?.let { bookUrl ->
                if (book.bookUrl == bookUrl) {
                    viewModel.cacheChapterNames.add(chapter.getFileName())
                    refreshResults()
                }
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun initBook(submit: Boolean = true) {
        countState = viewModel.searchResultCounts
        viewModel.book?.let {
            initCacheFileNames(it)
            durChapterIndex = intent.getIntExtra("searchChapterIndex", it.durChapterIndex)
            val query = if (viewModel.hasSearchState) viewModel.lastQuery
                else intent.getStringExtra("searchWord").orEmpty()
            queryState = query
            if (submit) startContentSearch(query)
        }
    }

    fun submitQuery(query: String) {
        startContentSearch(query.trim())
    }

    /** 失败态重试：沿用上一次关键词重新检索；空词不落检索。 */
    fun retrySearch() {
        val query = viewModel.lastQuery
        if (query.isNotBlank()) startContentSearch(query)
    }

    /** 点历史词条：回填并直接检索。 */
    fun pickHistory(key: String) {
        submitQuery(key)
    }

    /** 清空历史：先清画面档，DAO 后台删表条目；删除失败只记日志，不阻断页面。 */
    fun clearHistory() {
        historyState.clear()
        viewModel.clearHistory()
    }

    fun stopSearch() {
        searchJob?.cancel()
    }

    fun setReplaceEnabled(enabled: Boolean) {
        SearchContentViewModel.replaceEnabled = enabled
        replaceState = enabled
    }

    fun setRegexEnabled(enabled: Boolean) {
        SearchContentViewModel.regexReplace = enabled
        regexState = enabled
    }

    fun selectScope(scope: ContentSearchScope) {
        SearchContentViewModel.searchScope = scope
        scopeState = scope
        // 切换范围后按当前关键词重搜，不必再敲一次回车
        val query = viewModel.lastQuery
        if (query.isNotBlank()) startContentSearch(query)
    }

    fun scrollToTop() {
        scrollListTo(0)
    }

    fun scrollToBottom() {
        if (resultsState.isNotEmpty()) {
            scrollListTo(resultsState.size - 1)
        }
    }

    @SuppressLint("SetTextI18n")
    fun startContentSearch(query: String) {
        // 按章节搜索内容
        if (query.isBlank()) return
        val generation = ++searchGeneration
        searchJob?.cancel()
        val options = ContentSearchOptions(
            scope = SearchContentViewModel.searchScope,
            replace = SearchContentViewModel.replaceEnabled,
            regex = SearchContentViewModel.regexReplace,
            splitTitle = ReadBookConfig.splitChapterTitle,
            hideTitle = ReadBookConfig.titleMode == 2,
        )
        resultsState.clear()
        viewModel.searchResultList.clear()
        viewModel.searchResultCounts = 0
        viewModel.hasSearchState = true
        viewModel.lastQuery = query
        viewModel.searchResultMessage = null
        queryState = query
        countState = 0
        loadingState = true
        stopVisibleState = true
        statusState = SearchContentStatus.LOADING
        messageState = ""
        // 检索词落真实历史 DAO；入库失败不阻断检索本身。
        viewModel.saveHistoryKey(query)
        searchJob = lifecycleScope.launch {
            try {
                initJob?.join()
                val chapterList = withContext(IO) {
                    appDb.bookChapterDao.getChapterList(viewModel.bookUrl)
                }
                val anchorPos = if (options.scope == ContentSearchScope.ALL) -1 else {
                    chapterList.indexOfFirst { it.index == durChapterIndex }
                }
                val anchor = if (options.scope == ContentSearchScope.ALL) null else {
                    if (anchorPos < 0) throw ContentSearchAnchorException()
                    viewModel.searchAnchor?.takeIf { it.chapterIndex == durChapterIndex }
                        ?: throw ContentSearchAnchorException()
                }
                val chapters = when (options.scope) {
                    ContentSearchScope.ALL -> chapterList
                    ContentSearchScope.DOWN -> chapterList.subList(anchorPos, chapterList.size)
                    ContentSearchScope.UP -> chapterList.subList(0, anchorPos + 1).asReversed()
                }
                for (bookChapter in chapters) {
                    ensureActive()
                    if (!isLocalBook && !viewModel.cacheChapterNames.contains(bookChapter.getFileName())) {
                        if (anchor?.chapterIndex == bookChapter.index) throw ContentSearchAnchorException()
                        continue
                    }
                    val searchResults = withContext(IO) {
                        viewModel.searchChapter(query, bookChapter, options,
                            anchor?.takeIf { it.chapterIndex == bookChapter.index })
                    }
                    ensureActive()
                    if (generation != searchGeneration) return@launch
                    if (searchResults.isNotEmpty()) {
                        viewModel.searchResultList.addAll(searchResults)
                        viewModel.searchResultCounts = viewModel.searchResultList.size
                        countState = viewModel.searchResultCounts
                        resultsState.addAll(searchResults)
                    }
                }
                if (viewModel.searchResultCounts == 0) {
                    // 空结果：搜过但零命中，单独 EMPTY 档，不与失败混呈。
                    viewModel.searchResultMessage = R.string.search_content_empty
                    resultsState.add(SearchResult(resultText = getString(R.string.search_content_empty)))
                    statusState = SearchContentStatus.EMPTY
                    messageState = getString(R.string.search_content_empty)
                } else {
                    statusState = SearchContentStatus.DONE
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ContentSearchAnchorException) {
                ensureActive()
                if (generation != searchGeneration) return@launch
                viewModel.searchResultMessage = R.string.content_search_anchor_unavailable
                resultsState.add(SearchResult(resultText = getString(R.string.content_search_anchor_unavailable)))
                statusState = SearchContentStatus.FAILED
                messageState = getString(R.string.content_search_anchor_unavailable)
            } catch (_: PatternSyntaxException) {
                // 正则解析失败：搜不了，落 FAILED 档给重试，不当作零命中。
                if (generation != searchGeneration) return@launch
                statusState = SearchContentStatus.FAILED
                messageState = getString(R.string.content_search_invalid_regex)
            } catch (e: Exception) {
                AppLog.put("全文搜索出错\n${e.localizedMessage}", e)
                if (generation != searchGeneration) return@launch
                statusState = SearchContentStatus.FAILED
                messageState = "检索中断，请检查网络或章节缓存后重试"
            } finally {
                if (generation == searchGeneration) {
                    stopVisibleState = false
                    loadingState = false
                }
            }
        }
    }

    private val isLocalBook: Boolean
        get() = viewModel.book?.isLocal == true

    fun openSearchResult(searchResult: SearchResult, index: Int) {
        searchJob?.cancel()
        val results = viewModel.searchResultList.toList()
        postEvent(EventBus.SEARCH_RESULT, results)
        val searchData = Intent()
        val key = System.currentTimeMillis()
        IntentData.put("searchResult$key", searchResult)
        IntentData.put("searchResultList$key", results)
        searchData.putExtra("key", key)
        searchData.putExtra("index", index)
        setResult(RESULT_OK, searchData)
        finish()
    }

    fun durChapterIndex(): Int {
        return durChapterIndex
    }

    override fun renderCompose() {
        setContent {
            SearchContentScreen(
                query = queryState,
                results = resultsState,
                countText = resultCountText,
                loading = loadingState,
                stopVisible = stopVisibleState,
                status = statusState,
                message = messageState,
                history = historyState,
                scope = scopeState,
                replaceEnabled = replaceState,
                regexEnabled = regexState,
                currentChapterIndex = durChapterIndex,
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onSubmitQuery = ::submitQuery,
                onStop = ::stopSearch,
                onSetReplace = ::setReplaceEnabled,
                onSetRegex = ::setRegexEnabled,
                onSelectScope = ::selectScope,
                onOpenResult = ::openSearchResult,
                onPickHistory = ::pickHistory,
                onClearHistory = ::clearHistory,
                onRetry = ::retrySearch,
                onScrollToTop = ::scrollToTop,
                onScrollToBottom = ::scrollToBottom,
                listState = listState,
            )
        }
    }
}
