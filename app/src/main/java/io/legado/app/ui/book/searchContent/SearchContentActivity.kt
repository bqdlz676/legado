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

/**
 * 书内全文搜索（落文 Compose 壳宿主）。
 *
 * 章节遍历 / 上下 / 全局范围 / 替换净化 / 正则 / 锚点回退 / 结果回传 / 停止任务的业务行为
 * 原样保留，数据流仍走 [SearchContentViewModel]；旧 RecyclerView + [SearchContentAdapter]
 * + XML 布局保留在仓内不删，画面层由 [SearchContentScreen] 自绘。类名与 Manifest 入口不变。
 */
class SearchContentActivity :
    VMBaseActivity<ViewBinding, SearchContentViewModel>(),
    SearchContentAdapter.Callback {

    override val viewModel by viewModels<SearchContentViewModel>()

    override val isComposeContentView = true

    private val resultsState = mutableStateListOf<SearchResult>()
    private val listState = LazyListState(0, 0)
    private var queryState by mutableStateOf("")
    private var countState by mutableStateOf(0)
    private var loadingState by mutableStateOf(false)
    private var stopVisibleState by mutableStateOf(false)
    private var scopeState by mutableStateOf(SearchContentViewModel.searchScope)
    private var replaceState by mutableStateOf(SearchContentViewModel.replaceEnabled)
    private var regexState by mutableStateOf(SearchContentViewModel.regexReplace)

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
        }
        countState = viewModel.searchResultCounts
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
                    viewModel.searchResultMessage = R.string.search_content_empty
                    resultsState.add(SearchResult(resultText = getString(R.string.search_content_empty)))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: ContentSearchAnchorException) {
                ensureActive()
                if (generation != searchGeneration) return@launch
                viewModel.searchResultMessage = R.string.content_search_anchor_unavailable
                resultsState.add(SearchResult(resultText = getString(R.string.content_search_anchor_unavailable)))
            } catch (e: Exception) {
                AppLog.put("全文搜索出错\n${e.localizedMessage}", e)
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

    override fun openSearchResult(searchResult: SearchResult, index: Int) {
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

    override fun durChapterIndex(): Int {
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
                onScrollToTop = ::scrollToTop,
                onScrollToBottom = ::scrollToBottom,
                listState = listState,
            )
        }
    }
}
