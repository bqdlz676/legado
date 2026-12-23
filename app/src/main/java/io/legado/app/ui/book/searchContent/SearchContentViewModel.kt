package io.legado.app.ui.book.searchContent


import android.app.Application
import io.legado.app.base.BaseViewModel
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.findContentMatches
import io.legado.app.ui.main.search.SearchHistoryEntry
import io.legado.app.ui.main.search.SearchHistoryLimit
import io.legado.app.utils.ChineseUtils
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class SearchContentViewModel(application: Application) : BaseViewModel(application) {
    companion object {
        /*
         * 三个搜索选项都记住上次选择 (AppConfig), 首次安装取默认值:
         * 范围=全书、替换=关、正则=关 —— 与改动前的启动状态完全一致。
         */

        /** 替换净化 */
        var replaceEnabled: Boolean
            get() = AppConfig.contentSearchReplace
            set(value) {
                AppConfig.contentSearchReplace = value
            }

        /** 正则模式 */
        var regexReplace: Boolean
            get() = AppConfig.contentSearchRegex
            set(value) {
                AppConfig.contentSearchRegex = value
            }

        /**
         * 搜索范围: 记住上次的选择 (AppConfig), 首次安装默认全书。
         * 只把读写委托给配置, 调用方写法不变。
         */
        var searchScope: ContentSearchScope
            get() = ContentSearchScope.values()
                .getOrElse(AppConfig.contentSearchScope) { ContentSearchScope.ALL }
            set(value) {
                AppConfig.contentSearchScope = value.ordinal
            }
    }
    var bookUrl: String = ""
    var book: Book? = null
    internal var searchAnchor: ContentSearchAnchor? = null
    private var contentProcessor: ContentProcessor? = null
    var hasSearchState = false
    var lastQuery: String = ""
    var searchResultMessage: Int? = null
    var searchResultCounts = 0
    val cacheChapterNames = hashSetOf<String>()
    val searchResultList: MutableList<SearchResult> = mutableListOf()

    /**
     * 最近查询历史词表（按最后使用时间倒序）。持久化走既有真实 DAO
     * [appDb.searchKeywordDao]（表 `search_keywords`），本类只做读写装配，不改 model/。
     */
    val historyList: MutableList<String> = mutableListOf()

    fun initBook(bookUrl: String, success: () -> Unit) {
        this.bookUrl = bookUrl
        execute {
            book = appDb.bookDao.getBook(bookUrl)
            book?.let {
                contentProcessor = ContentProcessor.get(it.name, it.origin)
            }
            refreshHistory()
        }.onSuccess {
            success.invoke()
        }
    }

    // ── 搜索历史：真实 DAO 读写 ──

    /** 重新从 DAO 拉取历史词表（按 lastUseTime 倒序）；DAO 读失败不阻断检索页。 */
    fun loadHistory() {
        execute { refreshHistory() }
    }

    /** 写入 / 置顶一条历史；重复词累加 usage 并刷新时间，超限按最久未用逐出。 */
    fun saveHistoryKey(raw: String) {
        val key = normalizeKey(raw) ?: return
        execute {
            runCatching {
                appDb.searchKeywordDao.get(key)?.let {
                    it.usage += 1
                    it.lastUseTime = System.currentTimeMillis()
                    appDb.searchKeywordDao.update(it)
                } ?: appDb.searchKeywordDao.insert(SearchKeyword(key, 1))
                trimHistory()
                refreshHistory()
            }.onFailure { AppLog.put("保存书内搜索关键词失败\n${it.localizedMessage}", it) }
        }
    }

    /** 清空全部历史；清空失败只记日志，不弹崩。 */
    fun clearHistory() {
        execute {
            runCatching { appDb.searchKeywordDao.deleteAll() }
                .onFailure { AppLog.put("清空书内搜索历史失败\n${it.localizedMessage}", it) }
            refreshHistory()
        }
    }

    private fun refreshHistory() {
        historyList.clear()
        historyList.addAll(
            appDb.searchKeywordDao.all
                .sortedByDescending { it.lastUseTime }
                .map { it.word }
        )
    }

    private fun trimHistory() {
        val all = appDb.searchKeywordDao.all
        val overflow = SearchHistoryLimit.overflow(all.map { SearchHistoryEntry(it.word, it.lastUseTime) })
        if (overflow.isEmpty()) return
        val doomed = all.filter { it.word in overflow }
        if (doomed.isNotEmpty()) appDb.searchKeywordDao.delete(*doomed.toTypedArray())
    }

    /** 归一：去首尾空白、折叠内部空白、小写；空白串返回 null（不入库）。 */
    private fun normalizeKey(raw: String?): String? {
        val key = raw?.trim()?.replace(Regex("\\s+"), " ")?.lowercase()
        return key?.ifEmpty { null }
    }

    internal suspend fun searchChapter(
        query: String,
        chapter: BookChapter,
        options: ContentSearchOptions,
        anchor: ContentSearchAnchor? = null,
    ): List<SearchResult> {
        val searchResultsWithinChapter: MutableList<SearchResult> = mutableListOf()
        val book = book ?: return searchResultsWithinChapter
        val chapterContent = BookHelp.getContent(book, chapter) ?: run {
            if (anchor != null) throw ContentSearchAnchorException()
            return searchResultsWithinChapter
        }
        currentCoroutineContext().ensureActive()
        // 繁简转换只用于本链展示，改局部变量，不回写 DB 实体标题，避免污染目录与进度比对。
        val chapterTitle = when (AppConfig.chineseConverterType) {
            1 -> ChineseUtils.t2s(chapter.title)
            2 -> ChineseUtils.s2t(chapter.title)
            else -> chapter.title
        }
        currentCoroutineContext().ensureActive()
        val processor = contentProcessor ?: return searchResultsWithinChapter
        val processed = processor.getContent(
            book, chapter, chapterContent, useReplace = options.replace
        )
        val (mContent, titleLength) = if (options.scope == ContentSearchScope.ALL) {
            processed.toString() to processed.titleLength
        } else {
            directionalContentSearchText(processed.toString(), processed.titleLength,
                processed.displayTitle.orEmpty(), options.splitTitle, options.hideTitle, chapter.isVolume,
                ReadBookConfig.paragraphIndent)
        }
        val searchText = if (options.scope == ContentSearchScope.ALL) null else
            ContentSearchText(chapter.index, mContent, titleLength)
        val anchorPosition = anchor?.let { searchText?.resolve(it) }
        if (anchor != null && anchorPosition == null) throw ContentSearchAnchorException()
        val positions = searchPosition(mContent, query, options.regex)
        positions.forEachIndexed { index, range ->
            currentCoroutineContext().ensureActive()
            val construct = getResultAndQueryIndex(mContent, range.first, query)
            // 命中长度取内核区间实长（正则匹配值可能比模板短 / 长），不用 query.length 猜。
            val matchLength = range.last + 1 - range.first
            val result = SearchResult(
                resultCountWithinChapter = index,
                resultText = construct.second,
                chapterTitle = chapterTitle,
                query = query,
                chapterIndex = chapter.index,
                queryIndexInResult = construct.first,
                queryIndexInChapter = range.first,
                isRegex = options.regex,
                contentAnchor = searchText?.anchor(range.first),
                // 章节名前缀边界之前的命中归“章节名命中”，其余归“正文命中”。
                isTitleHit = range.first < titleLength,
                queryMatchLength = matchLength,
            )
            searchResultsWithinChapter.add(result)
        }
        return selectContentSearchResults(searchResultsWithinChapter, options.scope, anchorPosition)
    }

    private suspend fun searchPosition(content: String, pattern: String, regex: Boolean): List<IntRange> {
        val context = currentCoroutineContext()
        // 正则语法错误不在此吞成空命中：抛给 Activity 落 FAILED 态（文案 content_search_invalid_regex），
        // 与“搜完零命中”的 EMPTY 态分开。
        return findContentMatches(content, pattern, regex, matchCase = true) { context.ensureActive() }
    }

    private fun getResultAndQueryIndex(
        content: String,
        queryIndexInContent: Int,
        query: String
    ): Pair<Int, String> {
        // 上下文片段优先走 core SearchSnippetBuilder（按段界收窗、合并相邻命中、超限收窄补省略号）；
        // 内核数据不足 / 无片段时回落既有固定 ±20 字窗口，不出空白态、不丢命中。
        ComputeSnippetBridge.snippetAround(content, queryIndexInContent, query)?.let { return it }
        // 左右移动20个字符，构建关键词周边文字，在搜索结果里显示
        // 判断段落，只在关键词所在段落内分割
        // 利用标点符号分割完整的句
        // length和设置结合，自由调整周边文字长度
        val length = 20
        var po1 = queryIndexInContent - length
        var po2 = queryIndexInContent + query.length + length
        if (po1 < 0) {
            po1 = 0
        }
        if (po2 > content.length) {
            po2 = content.length
        }
        val queryIndexInResult = queryIndexInContent - po1
        val newText = content.substring(po1, po2)
        return queryIndexInResult to newText
    }

}
