package io.legado.app.ui.book.explore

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
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.widget.number.NumberPickerDialog
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.launch

/**
 * 发现列表（落文 Compose 壳宿主）。
 *
 * 分类分页 / 上下翻页 / 书架与阅读记录标识 / 批量加入书架 / 页码跳选的业务行为原样保留，
 * 数据流仍走 [ExploreShowViewModel]；旧 RecyclerView + [ExploreShowAdapter] + XML 布局
 * 保留在仓内不删，画面层由 [ExploreShowScreen] 自绘。类名与 Manifest 入口保持不变。
 */
class ExploreShowActivity : VMBaseActivity<ViewBinding, ExploreShowViewModel>(),
    ExploreShowAdapter.CallBack {

    override val viewModel by viewModels<ExploreShowViewModel>()

    override val isComposeContentView = true

    private val booksState = mutableStateListOf<SearchBook>()
    private val categoriesState = mutableStateListOf<ExploreCategory>()
    private var selectedCategoryState by mutableStateOf<ExploreCategory?>(null)
    private var titleState by mutableStateOf("")
    private var pageState by mutableStateOf(1)
    private var busyState by mutableStateOf(false)
    private var categoriesVisible by mutableStateOf(false)
    private var readRecordChecked by mutableStateOf(AppConfig.showSearchReadRecord)
    private var loadingBottom by mutableStateOf(false)
    private var loadingTop by mutableStateOf(false)
    private var bottomMessage by mutableStateOf<String?>(null)
    private var topMessage by mutableStateOf<String?>(null)
    private var hasMoreState by mutableStateOf(true)
    private val listState = LazyListState(0, 0)

    private var oldPage = -1
    private var isClearAll = false

    private val isDiscoveryEntry: Boolean
        get() = intent.getBooleanExtra("showExploreCategories", false)

    // ── 测试等价事实钩子：旧视图树遍历（recyclerView / categoriesContainer / titleBar.menu）
    // 迁 Compose 后，由这些只读事实承接同一组断言，强度不降。 ──

    val books: List<SearchBook>
        get() = booksState.toList()
    val categories: List<ExploreCategory>
        get() = categoriesState.toList()
    val selectedCategory: ExploreCategory?
        get() = selectedCategoryState
    val screenTitle: String
        get() = titleState
    val currentPage: Int
        get() = pageState
    val readRecordMenuChecked: Boolean
        get() = readRecordChecked
    val categoriesMenuChecked: Boolean
        get() = AppConfig.showExploreCategories
    val hasCategoriesMenu: Boolean
        get() = isDiscoveryEntry
    val isCategoriesVisible: Boolean
        get() = categoriesVisible

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        titleState = intent.getStringExtra("exploreName").orEmpty()
        viewModel.booksData.observe(this) { upData(it) }
        viewModel.categoryData.observe(this) {
            titleState = it.title
            selectedCategoryState = it
        }
        viewModel.categoriesData.observe(this) { updateCategories() }
        viewModel.initData(intent, savedInstanceState)
        viewModel.errorLiveData.observe(this) {
            if (it != null) bottomMessage = it
        }
        viewModel.errorTopLiveData.observe(this) {
            if (it != null) topMessage = it
        }
        // 旧实现按 payload 局部刷新书架 / 阅读记录圆点；Compose 条目圆点直接由 VM 回调派生，
        // 数据到达即重组，无需 payload 通道。
        viewModel.upAdapterLiveData.observe(this) { }
        viewModel.pageLiveData.observe(this) { pageState = it }
        viewModel.addBooksBusy.observe(this) { busyState = it }
    }

    override fun onResume() {
        super.onResume()
        updateCategories()
        readRecordChecked = AppConfig.showSearchReadRecord
        viewModel.upAdapterLiveData.postValue("hasReadRecord")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        viewModel.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun renderCompose() {
        setContent {
            ExploreShowScreen(
                title = titleState,
                books = booksState,
                categories = categoriesState,
                selectedCategory = selectedCategoryState,
                page = pageState,
                addBooksBusy = busyState,
                categoriesVisible = categoriesVisible,
                readRecordChecked = readRecordChecked,
                loadingBottom = loadingBottom,
                loadingTop = loadingTop,
                bottomMessage = bottomMessage,
                topMessage = topMessage,
                hasMore = hasMoreState,
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onToggleCategories = ::toggleCategoriesMenu,
                onToggleReadRecord = ::toggleReadRecordMenu,
                onAddLoadedBooks = ::alertAddLoadedBooksToShelf,
                onPickPage = ::pickPage,
                onSelectCategory = ::selectCategory,
                onBookClick = ::showBookInfo,
                onLoadMore = ::scrollToBottom,
                onLoadTop = ::scrollToTop,
                inBookshelf = ::isInBookshelf,
                hasReadRecord = ::hasReadRecord,
                listState = listState,
                actions = buildActions(),
            )
        }
    }

    private fun buildActions(): List<io.legado.app.ui.components.ToolAction> {
        val actions = arrayListOf<io.legado.app.ui.components.ToolAction>()
        if (isDiscoveryEntry) {
            actions += io.legado.app.ui.components.ToolAction(
                label = getString(R.string.show_explore_categories),
                onClick = ::toggleCategoriesMenu,
            )
        }
        actions += io.legado.app.ui.components.ToolAction(
            label = getString(R.string.show_search_read_record),
            onClick = ::toggleReadRecordMenu,
        )
        actions += io.legado.app.ui.components.ToolAction(
            label = getString(R.string.add_loaded_books_to_bookshelf),
            onClick = ::alertAddLoadedBooksToShelf,
            enabled = !busyState,
        )
        actions += io.legado.app.ui.components.ToolAction(
            label = getString(R.string.menu_page, pageState),
            onClick = ::pickPage,
        )
        return actions
    }

    private fun updateCategories() {
        val show = isDiscoveryEntry && AppConfig.showExploreCategories
        if (show) viewModel.loadCategories()
        val cats = viewModel.categoriesData.value.orEmpty().map {
            ExploreCategory(it.title, it.url.orEmpty())
        }
        categoriesState.clear()
        categoriesState.addAll(cats)
        categoriesVisible = show && cats.isNotEmpty()
        selectedCategoryState = viewModel.categoryData.value
    }

    fun toggleCategoriesMenu() {
        if (!isDiscoveryEntry) return
        AppConfig.showExploreCategories = !AppConfig.showExploreCategories
        updateCategories()
    }

    private fun toggleReadRecordMenu() {
        AppConfig.showSearchReadRecord = !AppConfig.showSearchReadRecord
        readRecordChecked = AppConfig.showSearchReadRecord
        viewModel.upAdapterLiveData.postValue("hasReadRecord")
    }

    private fun selectCategory(category: ExploreCategory) {
        if (category != viewModel.categoryData.value) {
            isClearAll = false
            scrollListTo(0)
            viewModel.switchCategory(category)
        }
    }

    private fun scrollListTo(index: Int, offset: Int = 0) {
        lifecycleScope.launch { listState.scrollToItem(index, offset) }
    }

    /** 测试钩子：按行 / 列选中分类，等价旧 TabLayout.Tab#select()。 */
    fun selectCategoryAt(row: Int, index: Int) {
        val rows = splitExploreCategoryRows(categoriesState)
        rows.getOrNull(row)?.getOrNull(index)?.let { selectCategory(it) }
    }

    private fun pickPage() {
        val page = pageState
        NumberPickerDialog(this)
            .setTitle(getString(R.string.change_page))
            .setMaxValue(999)
            .setMinValue(1)
            .setValue(page)
            .show { picked ->
                if (picked != page) {
                    oldPage = picked
                    viewModel.skipPage(picked)
                    loadingTop = false
                    hasMoreState = true
                    isClearAll = true
                    booksState.clear()
                    viewModel.explore()
                }
            }
    }

    private fun alertAddLoadedBooksToShelf() {
        val loadedBooks = viewModel.getLoadedBooks()
        if (loadedBooks.isEmpty()) {
            toastOnUi(R.string.no_loaded_books_to_add)
            return
        }
        alert(titleResource = R.string.add_loaded_books_to_bookshelf) {
            setMessage(
                getString(R.string.add_loaded_books_to_bookshelf_message, loadedBooks.size)
            )
            yesButton {
                val started = viewModel.addLoadedBooksToShelf(loadedBooks)
                if (!started) {
                    toastOnUi(R.string.add_loaded_books_to_bookshelf_in_progress)
                }
            }
            noButton()
        }
    }

    private fun upData(state: ExploreListState) {
        val hadBooks = booksState.isNotEmpty()
        val headerCount = if (oldPage > 1) 1 else 0
        val position = listState.firstVisibleItemIndex - headerCount
        val anchor = booksState.getOrNull(position)?.bookUrl
        val offset = listState.firstVisibleItemScrollOffset
        booksState.clear()
        booksState.addAll(state.books)
        oldPage = state.firstPage
        loadingTop = false
        when {
            state.loading -> {
                loadingBottom = true
                bottomMessage = null
            }
            state.books.isEmpty() -> {
                loadingBottom = false
                bottomMessage = getString(R.string.empty)
                hasMoreState = false
            }
            !state.hasMore -> {
                loadingBottom = false
                bottomMessage = null
                hasMoreState = false
            }
            else -> {
                hasMoreState = true
                loadingBottom = false
                bottomMessage = null
            }
        }
        if (hadBooks && state.prependCount != null && position >= 0) {
            val target = booksState.indexOfFirst { it.bookUrl == anchor }
            if (target >= 0) {
                scrollListTo(target + if (oldPage > 1) 1 else 0, offset)
            }
        } else if (!state.loading && isClearAll) {
            scrollListTo(if (oldPage > 1) 1 else 0)
            isClearAll = false
        }
    }

    private fun scrollToBottom(forceLoad: Boolean = false) {
        if ((hasMoreState && !loadingBottom && !loadingTop) || forceLoad) {
            hasMoreState = true
            loadingBottom = true
            viewModel.explore()
        }
    }

    private fun scrollToTop(forceLoad: Boolean = false) {
        if ((oldPage > 1 && !loadingBottom && !loadingTop) || forceLoad) {
            loadingTop = true
            viewModel.explore(oldPage - 1)
        } else if (oldPage <= 1) {
            viewModel.showPage(1)
        }
    }

    /** 测试钩子：首条可见书目 URL 与其滚动偏移，等价旧 LayoutManager 锚点回取。 */
    fun firstVisibleBook(): Pair<String?, Int> {
        val header = if (oldPage > 1) 1 else 0
        val idx = listState.firstVisibleItemIndex - header
        return booksState.getOrNull(idx)?.bookUrl to listState.firstVisibleItemScrollOffset
    }

    /** 测试钩子：按条目位置 + 偏移滚动，等价旧 LayoutManager#scrollToPositionWithOffset。 */
    fun scrollToItem(index: Int, offset: Int) {
        scrollListTo(index, offset)
    }

    override fun isInBookshelf(book: SearchBook): Boolean {
        return viewModel.isInBookShelf(book)
    }

    override fun hasReadRecord(book: SearchBook): Boolean {
        return viewModel.hasReadRecord(book)
    }

    /** 测试钩子：阅读记录圆点可见性，等价旧 Adapter `!isInBookshelf && hasReadRecord` 派生。 */
    fun readRecordIndicatorVisible(book: SearchBook): Boolean {
        return !isInBookshelf(book) && hasReadRecord(book)
    }

    override fun showBookInfo(book: SearchBook) {
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
            putExtra("bookUrl", book.bookUrl)
        }
    }
}

internal fun <T> splitExploreCategoryRows(categories: List<T>): List<List<T>> {
    if (categories.isEmpty()) return emptyList()
    val rowCount = ((categories.size - 1) / 10 + 1).coerceAtMost(3)
    val perRow = categories.size / rowCount
    val extra = categories.size % rowCount
    var start = 0
    return List(rowCount) { row ->
        val end = start + perRow + if (row < extra) 1 else 0
        categories.subList(start, end).also { start = end }
    }
}
