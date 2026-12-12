package io.legado.app.ui.main.bookshelf

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import io.legado.app.base.BaseFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.help.config.AppConfig
import io.legado.app.help.sensor.GyroBridge
import io.legado.app.ui.book.import.local.ImportBookActivity
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.read.sharecard.ShareCardExporter
import io.legado.app.ui.book.read.sharecard.ShareCardFlow
import io.legado.app.ui.book.read.sharecard.ShareCardInput
import io.legado.app.ui.book.read.sharecard.ShareCardPreviewSheet
import io.legado.app.ui.book.read.sharecard.ShareWatermarkConfig
import io.legado.app.ui.book.read.stats.ReadStatsActivity
import io.legado.app.model.bookshelf.BundledBooksImporter
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.main.gallery.WarGallerySheet
import io.legado.app.ui.main.search.InkSearchViewModel
import io.legado.app.ui.main.search.SearchIntent
import io.legado.app.ui.main.search.SearchResultItem
import io.legado.app.ui.main.search.SourceCompareEntry
import io.legado.app.utils.flowWithLifecycleAndDatabaseChangeFirst
import io.legado.app.utils.sendToClip
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 落文 · U4 书架宿主 Fragment（切片-10）。
 *
 * 只借用排版引擎那一侧的书籍数据与阅读跳转，界面、列表、卡片、空态全部由 [BookshelfScreen]
 * Compose 自绘。数据库订阅 / 跳转动作在本类接线，画面层不碰 Room 实体。
 *
 * 类名与 `position` 构造口径由 [MainFragmentInterface] 与入口 Activity 反射引用，不可改名。
 */
class InkShelfFragment() : BaseFragment(0), MainFragmentInterface {

    constructor(position: Int) : this() {
        arguments = Bundle().apply { putInt("position", position) }
    }

    override val position: Int? get() = arguments?.getInt("position")

    private var flowJob: Job? = null

    /** 槽位可见性口径（D1）：onHiddenChanged 回填；申领桥只在 resumed 且未 hidden 时进行。 */
    private var shelfHidden = false

    private var books: List<Book> = emptyList()
    private var state by mutableStateOf(ShelfState.INIT_LOADING)
    private var uiBooks by mutableStateOf(emptyList<ShelfBookUi>())

    /** X101：书架分组全量（真实 BookGroup 行），分组筛选 facet 名源；与书卷流各自独立订阅。 */
    private var groups: List<BookGroup> = emptyList()

    /**
     * X101：本地搜索 / 筛选态（会话内内存持有，不落盘）。
     * 查询词 + 状态 / 分组 / 来源三类选中位；进程内保留，进程死亡清空属预期（理由见 ShelfFilterState KDoc）。
     */
    private var filterState by mutableStateOf(ShelfFilterState())

    /** 分组流作业句柄：视图销毁随书卷流一并取消。 */
    private var groupJob: Job? = null

    /** X54 书摘卡半屏预览挂接位：入参与开合状态由 Fragment 持有，预览件纯展示。 */
    private var previewCardInput: ShareCardInput? = null
    private var previewCardVisible by mutableStateOf(false)

    /** X59 军图聚合半屏挂接位：开合状态由 Fragment 持有，条目跳转在聚合件内直拉既有 Activity。 */
    private var galleryVisible by mutableStateOf(false)

    /** X69 分组管理半屏挂接位：开合状态由 Fragment 持有；分组 CRUD / 移书入组在半屏件内直拉既有 DAO。 */
    private var groupManageVisible by mutableStateOf(false)

    /**
     * 书架态三真源（U4）：读取阶段 / 有无书 / 有无网。三者任一变化都走
     * [ShelfStateDeriver] 重算同一份 [state]，宿内不再散写 `state = ShelfState.X`。
     */
    private var loadPhase: ShelfLoadPhase = ShelfLoadPhase.LOADING
    private var networkAvailable: Boolean = true

    /** 网络真源观察者：停留书架页断 / 恢复时立即重算，不必等数据库流下一次发射。 */
    private var networkObserver: ShelfNetworkObserver? = null

    /**
     * 浮层检索主控：复用既有搜索栈 ViewModel（联网书源检索 / 历史词 / 热门词双路流 /
     * 分页翻页全部归它编排），书架浮层只透传状态与回调，不另建第二套检索栈。
     * 作用域绑本 Fragment；与旧独立搜索 Activity 各自持有实例，互不干扰。
     */
    private val searchViewModel: InkSearchViewModel by viewModels()

    /** 回顶信号计数：每次 [gotoTop] 自增，画面层观察到变化即滚回首项。 */
    private var scrollTopSignal by mutableStateOf(0)

    /**
     * 跨页检索请求：非书架页（发现 / 书详情 / 书源管理 / 阅读记录 / 外部分享）经
     * [ShelfSearchRouter] 改道后投递到这里；画面层按序号打开浮层并回填初始词 / 作用域。
     * 冷启时由 [onFragmentCreated] 从 [ShelfSearchHandoff] 消费排队请求。
     */
    private var searchRequest by mutableStateOf<ShelfSearchRequest?>(null)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setContent {
            val searchUiState by searchViewModel.uiState.collectAsState()
            // X101：三类 facet 由当前书卷 + 真实分组表纯层现算；选中位归 filterState，不另存副本。
            val statusFacets = ShelfLocalFilter.statusFacets(books, filterState.statuses)
            val groupFacets = ShelfLocalFilter.groupFacets(books, groups, filterState.groupIds)
            val sourceFacets = ShelfLocalFilter.sourceFacets(books, filterState.sourceKeys)
            BookshelfScreen(
                state = state,
                books = uiBooks,
                newBookCount = uiBooks.count { it.isNew },
                scrollTopSignal = scrollTopSignal,
                // Q441：视差开关偏好归宿主（Fragment 侧 appCtx 已初始化；Compose 屏自身不碰 AppConfig）。
                parallaxEnabled = AppConfig.shelfParallaxEnabled,
                onPersistParallax = ::onPersistParallaxPreference,
                // 阅读留痕统计页：页眉图标拉起统计屏；事件流落库与聚合在 stats 包内，宿主只跳转。
                onOpenStats = { startActivity<ReadStatsActivity>() },
                // X59：军图聚合半屏（舆图 / 战役 / 星象 / 纪年中枢）；条目跳转归聚合件内直拉。
                onOpenGallery = { galleryVisible = true },
                // X69：分组管理半屏；回调只翻开合槽位，分组读写归半屏件既有 DAO 链。
                onOpenGroups = { groupManageVisible = true },
                // X101：本地搜索 / 筛选态与 facet 透传；条件回调就地翻转选中位 / 一键复位。
                filterState = filterState,
                statusFacets = statusFacets,
                groupFacets = groupFacets,
                sourceFacets = sourceFacets,
                rawBookCount = books.size,
                onShelfQueryChange = { query ->
                    filterState = filterState.copy(query = query)
                },
                onToggleShelfStatus = { status ->
                    filterState = filterState.copy(statuses = filterState.statuses.toggle(status))
                },
                onToggleShelfGroup = { groupId ->
                    filterState = filterState.copy(groupIds = filterState.groupIds.toggle(groupId))
                },
                onToggleShelfSource = { sourceKey ->
                    filterState = filterState.copy(sourceKeys = filterState.sourceKeys.toggle(sourceKey))
                },
                onClearShelfFilter = { filterState = filterState.reset() },
                networkAvailable = networkAvailable,
                onOpenBook = ::openBook,
                onImport = ::openImport,
                onDeleteBook = ::deleteBook,
                onRetry = ::reload,
                searchUiState = searchUiState,
                searchRequest = searchRequest,
                onAttachSearch = { key, scope -> searchViewModel.attach(key, scope) },
                onDetachSearch = { searchViewModel.detachOverlay() },
                onQueryChange = { searchViewModel.dispatch(SearchIntent.QueryChange(it)) },
                onSubmitSearch = { searchViewModel.submit() },
                onPickHistory = { searchViewModel.pickHistory(it) },
                onRemoveHistory = { searchViewModel.removeHistory(it) },
                onClearHistory = { searchViewModel.clearHistory() },
                onClearQuery = { searchViewModel.dispatch(SearchIntent.ClearQuery) },
                onOpenSearchItem = ::openSearchItem,
                onRetrySearch = { searchViewModel.retry() },
                onLoadMore = { searchViewModel.loadMore() },
                onRetryLoadMore = { searchViewModel.retryLoadMore() },
                // 输入停顿后自动检索（不写历史）；显式回车仍走 submit（写历史）。
                onAutoSearch = { searchViewModel.submitTyping() },
                // X22 换源半屏：长按卡片打开同书多源对比；点选条目接既有读书 / 书详情链路。
                onOpenCompare = ::openCompareForBook,
                // X54：长按菜单「生成书摘卡」→ 书摘卡半屏预览 → ShareCardFlow 主链导出。
                onOpenShareCard = ::openShareCardForBook,
                // 置顶 / 导出批注集：菜单回调落库与落盘分享（宿主收口）。
                onPinBook = ::pinBook,
                onExportAnnotations = ::exportAnnotations,
                // X25：长按搜索结果条目打开同一块换源半屏；本地已藏书卷作基线传入。
                onOpenCompareItem = ::openCompareForSearchItem,
                onPickCompare = ::pickCompareSource,
                onDismissCompare = { searchViewModel.dismissCompare() },
            )

            // X54 书摘卡半屏预览：真实离屏渲染位图；确认导出走既有 ShareCardFlow 主链。
            previewCardInput?.let { input ->
                ShareCardPreviewSheet(
                    visible = previewCardVisible,
                    input = input,
                    watermark = ShareWatermarkConfig(enabled = true),
                    onDismiss = { previewCardVisible = false },
                    onExport = ::exportShareCardFromPreview,
                    onCopyPlain = ::copyShareCardPlain,
                )
            }

            // X59 军图聚合半屏：舆图 / 战役 / 星象 / 纪年中枢；条目直拉既有 Activity，无二级壳。
            WarGallerySheet(
                visible = galleryVisible,
                onDismiss = { galleryVisible = false },
            )

            // X69 分组管理半屏：分组新增 / 改名 / 排序 / 删除 / 移书入组；数据走既有 bookGroupDao / bookDao。
            BookGroupManageSheet(
                visible = groupManageVisible,
                onDismiss = { groupManageVisible = false },
            )
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        observeBooks()
        observeGroups()
        // 网络真源：书架页停留期间的断网 / 恢复必须即时改态（旧实现只在流发射时读一次）。
        startNetworkObserver()
        // 冷启 / 首次切槽时 Fragment 晚于 MainActivity 建栈：消费主壳排队的跨页检索请求。
        ShelfSearchHandoff.consume()?.let { openSearchRequest(it) }
    }

    /** 上网络观察：首次读一次在线态，之后由回调重算；重复调用幂等。 */
    private fun startNetworkObserver() {
        if (networkObserver == null) {
            networkObserver = ShelfNetworkObserver(requireContext()) { online ->
                networkAvailable = online
                recomputeState()
            }
        }
        networkObserver?.start()
        recomputeState()
    }

    /** 三真源 → 六态的唯一落点：所有改态路径都调它，不在此之外写 `state = ...`。 */
    private fun recomputeState() {
        state = ShelfStateDeriver.derive(
            bookCount = books.size,
            networkAvailable = networkAvailable,
            phase = loadPhase,
        )
    }

    /** 主壳把跨页检索请求投递给本 Fragment（已在栈中时由 MainActivity 直调）。 */
    fun openSearchRequest(request: ShelfSearchRequest) {
        searchRequest = request
    }

    /**
     * 返回键消费：新书架是单组平铺，没有旧版「子分组退回根分组」层级，
     * 因此不拦截返回键，交由 Activity 走退出 / 退到后台流程。
     */
    fun back(): Boolean = false

    /** 双击底部书柜 tab：列表滚回首项（旧版 gotoTop 的等价能力）。 */
    fun gotoTop() {
        scrollTopSignal++
    }

    /** 配置变更后重排：重新订阅书籍流，按最近阅读时间刷新顺序（旧版 upSort 等价能力）。 */
    fun upSort() = observeBooks()

    override fun onDestroyView() {
        flowJob?.cancel()
        flowJob = null
        groupJob?.cancel()
        groupJob = null
        // 网络观察随视图销毁注销：不注销会在 Fragment 重建后叠积回调，且持旧 lambda 漏宿主。
        networkObserver?.stop()
        networkObserver = null
        books = emptyList()
        // N1 补摘牌：视图销毁后不再保留持牌；release 只传身份串、不碰 Context/Activity，
        // 解挂后仍可安全调用（兜底写法见 releaseShelfBridge / acquireShelfBridge 注释）。
        syncShelfBridge()
        super.onDestroyView()
    }

    override fun onDestroy() {
        // N1 兜底：极端路径未走 onPause 即销毁时这里再裁一次；release 在桥侧按身份集合
        // 幂等去重，重复交还不会误拆其他宿主的牌（见报告 §3 序列四）。
        syncShelfBridge()
        super.onDestroy()
    }

    private fun observeBooks() {
        flowJob?.cancel()
        flowJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookDao.flowRoot()
                .map { list -> list.sortedByDescending { it.durChapterTime } }
                .flowWithLifecycleAndDatabaseChangeFirst(
                    viewLifecycleOwner.lifecycle,
                    Lifecycle.State.RESUMED,
                    AppDatabase.BOOK_TABLE_NAME,
                )
                .catch {
                    AppLog.put("落文书架读取失败", it)
                    loadPhase = ShelfLoadPhase.ERROR
                    recomputeState()
                }
                .conflate()
                .flowOn(Dispatchers.Default)
                .collect { list ->
                    books = list
                    // X101：先按筛选态收窄，再换算展示模型；未命中书卷不进卡片列表。
                    val filtered = ShelfLocalFilter.apply(list, filterState)
                    uiBooks = filtered.map { it.toShelfBookUi() }
                    loadPhase = ShelfLoadPhase.LOADED
                    // 网络态由观察者维护；这里只把「书变了」灌进同一推导，不自己判网。
                    recomputeState()
                }
        }
    }

    /**
     * 订阅分组全量流（`bookGroupDao.flowAll()`，含系统分组）；分组筛选 facet 的名称 / 位掩码全部取自真实行。
     * 订阅失败落空列表兜底：面板分组行不出芯片，不崩、不留白。
     */
    private fun observeGroups() {
        groupJob?.cancel()
        groupJob = viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookGroupDao.flowAll()
                .flowWithLifecycleAndDatabaseChangeFirst(
                    viewLifecycleOwner.lifecycle,
                    Lifecycle.State.RESUMED,
                    AppDatabase.BOOK_GROUP_TABLE_NAME,
                )
                .catch {
                    groups = emptyList()
                }
                .conflate()
                .flowOn(Dispatchers.Default)
                .collect { groupList ->
                    groups = groupList
                }
        }
    }

    private fun reload() {
        loadPhase = ShelfLoadPhase.LOADING
        recomputeState()
        observeBooks()
    }

    private fun Book.toShelfBookUi(): ShelfBookUi = shelfBookUi(
        id = bookUrl.ifBlank { name },
        title = name,
        author = author,
        durChapterIndex = durChapterIndex,
        totalChapterNum = totalChapterNum,
        chapterTitle = durChapterTitle,
        latestChapterTime = durChapterTime,
        pending = BundledBooksImporter.isPending(this),
        coverUrl = getDisplayCover(),
    )

    private fun openBook(ui: ShelfBookUi) {
        val book = books.firstOrNull { it.bookUrl == ui.id }
            ?: books.firstOrNull { it.name == ui.title && it.author == ui.author }
            ?: return
        // 待装条目不进阅读页：正文未落库，点开直接走数据馆补齐入口，避免空章节 / 空正文。
        if (BundledBooksImporter.isPending(book)) {
            BundledBooksImporter.requestFill(book)
            toastOnUi("正文待装，已为你打开数据馆补齐")
            return
        }
        startActivityForBook(book)
    }

    /**
     * 点开一条浮层检索结果：本地书架已藏的书卷走阅读页入口；书源联网带回的未藏书卷
     * 走书籍详情页，入参键（name / author / bookUrl）沿用旧检索页透传口径。
     */
    private fun openSearchItem(item: SearchResultItem) {
        val local = books.firstOrNull { it.bookUrl == item.id }
            ?: books.firstOrNull { it.name == item.title && it.author == item.author }
        if (local != null) {
            startActivityForBook(local)
            return
        }
        startActivity<BookInfoActivity> {
            putExtra("name", item.title)
            putExtra("author", item.author)
            putExtra("bookUrl", item.id)
        }
    }

    /**
     * 书架条目长按 → 打开换源半屏。
     *
     * 已藏书卷作为基线传给搜索栈：半屏先挂当前源，静默按书名回源补同书多源；
     * 本地未命中（理论上卡片都来自书架）也允许只带书名作者开半屏，兜底不崩。
     */
    private fun openCompareForBook(ui: ShelfBookUi) {
        val book = books.firstOrNull { it.bookUrl == ui.id }
            ?: books.firstOrNull { it.name == ui.title && it.author == ui.author }
        searchViewModel.openCompareForShelfBook(ui.title, ui.author, book)
    }

    /**
     * X54：书架条目「生成书摘卡」→ 装配书摘入参并打开半屏预览。
     *
     * 简介取 [Book.getDisplayIntro]（自定义简介优先），空回落占位，不产空 excerpt；进度脚注口径与
     * 阅读页一致（章节序 / 总数 / 百分比）。导出走 [ShareCardFlow] 既有主链，预览件不另写落盘。
     */
    private fun openShareCardForBook(ui: ShelfBookUi) {
        val book = books.firstOrNull { it.bookUrl == ui.id }
            ?: books.firstOrNull { it.name == ui.title && it.author == ui.author }
        val intro = book?.getDisplayIntro().orEmpty().ifBlank { "（暂无书籍简介）" }
        val totalChapter = book?.totalChapterNum ?: 0
        val durChapter = book?.durChapterIndex ?: 0
        val progressText = if (totalChapter > 0) {
            val pct = ((durChapter + 1) * 100 / totalChapter).coerceIn(0, 100)
            "第${durChapter + 1}章 / 共$totalChapter 章 · ${pct}%"
        } else {
            ""
        }
        previewCardInput = ShareCardInput(
            bookTitle = ui.title,
            author = ui.author,
            chapterTitle = ui.chapterText,
            excerpt = intro,
            progressText = progressText,
        )
        previewCardVisible = true
    }

    /** X54：预览确认后走 ShareCardFlow 主链导出并系统分享；失败回落纯文本剪贴板。 */
    private fun exportShareCardFromPreview(cfg: ShareWatermarkConfig) {
        val input = previewCardInput ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val result = ShareCardFlow.export(requireContext(), input, cfg)
            if (result.items.isNotEmpty()) {
                ShareCardExporter.shareImages(requireContext(), result.items)
                previewCardVisible = false
            } else {
                copyShareCardPlain()
            }
        }
    }

    /** X54：纯文本兜底复制（图片失败回落同一条剪贴板口径）。 */
    private fun copyShareCardPlain() {
        val input = previewCardInput ?: return
        val payload = if (input.chapterTitle.isBlank()) {
            input.excerpt
        } else {
            "${input.chapterTitle}\n\n${input.excerpt}"
        }
        requireContext().sendToClip(payload)
    }

    /**
     * 搜索结果条目长按 → 打开换源半屏（与书架长按同一块 [SourceCompareSheet]）。
     *
     * 基线口径与 [openSearchItem] 一致：先按 bookUrl 命中本地书架，回落书名 + 作者；
     * 本地已藏书卷作为基线传入搜索栈，半屏先挂当前源，静默回源补同书多源；未命中也允许
     * 只带书名作者开半屏，兜底不崩。点选分流仍走 [pickCompareSource] 既有链路。
     */
    private fun openCompareForSearchItem(item: SearchResultItem) {
        val local = books.firstOrNull { it.bookUrl == item.id }
            ?: books.firstOrNull { it.name == item.title && it.author == item.author }
        searchViewModel.openCompareForShelfBook(item.title, item.author, local)
    }

    /**
     * 半屏点选某源：先随动选中键，再按条目副本接既有链路进入阅读。
     *
     * 分流口径与 [openSearchItem] 一致：
     * - 本地已藏且条目即当前源：直进阅读页（[startActivityForBook]）；
     * - 其余带副本 URL 的条目：写书详情页（[BookInfoActivity]），由详情链路按所选源载入再进阅读；
     * - 无副本 URL 的兜底条目：只带书名作者进详情页按名检索，不空挂、不崩。
     *
     * 换源后的目录校验 / 源替换落库归详情页既有链路（core 边界，书架侧不重复实现 TOC 拉取）。
     */
    private fun pickCompareSource(entry: SourceCompareEntry) {
        val state = searchViewModel.compareSheet
        searchViewModel.pickCompareSource(entry)
        if (state == null) {
            searchViewModel.dismissCompare()
            return
        }
        val local = books.firstOrNull { it.bookUrl == entry.bookUrl }
            ?: books.firstOrNull { it.name == state.title && it.author == state.author }
        when {
            local != null && entry.current -> startActivityForBook(local)
            entry.bookUrl.isNotBlank() -> startActivity<BookInfoActivity> {
                putExtra("name", state.title)
                putExtra("author", state.author)
                putExtra("bookUrl", entry.bookUrl)
                putExtra("origin", entry.sourceKey)
                putExtra("originName", entry.sourceName)
            }
            else -> startActivity<BookInfoActivity> {
                putExtra("name", state.title)
                putExtra("author", state.author)
            }
        }
        searchViewModel.dismissCompare()
    }

    override fun onPause() {
        super.onPause()
        searchViewModel.pause()
        // 切后台交还；裁决口径统一走 syncShelfBridge（PAUSED 态 visible 必为 false），不另写 if。
        syncShelfBridge()
    }

    override fun onResume() {
        super.onResume()
        searchViewModel.resume()
        // 回前台补申领 / 维持持牌；闸门口径与其他四处一致，走唯一裁决入口。
        syncShelfBridge()
    }

    /**
     * Q441：切到其他 Tab（Fragment 被 hide）即交还持牌；回到书架槽按开关口径重新申领。
     * 为什么不走 onPause：同屏 Tab 切换不触发 Fragment onPause，hide/show 才是槽位可见性口径。
     */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        shelfHidden = hidden
        // hidden=true 停桥（Q441 功耗要求，不放宽）；hidden=false 由裁决入口二次判断 RESUMED（N2 收口）。
        syncShelfBridge()
    }

    /**
     * 视差开关回调（D1）：先落偏好，再交裁决入口统一比对可见性——
     * 关 → 交还；开 → 仅 resumed 且未 hidden 时申领；不可见不抢传感器，
     * 回到可见由 onResume / onHiddenChanged 补申领。平滑值 / 阴影由 Compose 状态层
     * `setEnabled(false)` 回中、D2 守卫兜底归零。
     */
    private fun onPersistParallaxPreference(enabled: Boolean) {
        AppConfig.shelfParallaxEnabled = enabled
        syncShelfBridge()
    }

    /**
     * 桥持牌状态唯一裁决入口（Q-458，N1/N2 收口）：申领 / 交还判定只写这一处，
     * onResume、onPause、onHiddenChanged（双向）、开关回调、onDestroyView/onDestroy 全部走它。
     * 为什么收敛：此前判定散在四处各写一份 if——开关回调叠了 RESUMED 闸门、
     * onHiddenChanged(false) 漏叠，口径必然不齐（这正是 N2 的根因）；单点裁决后不可再造第二份闸门。
     *
     * 口径：申领仅当「偏好开启 && 生命周期至少 RESUMED && 未被藏槽」三者同时成立；
     * 其余一切路径——切后台、切 Tab、关开关、视图 / Fragment 销毁——一律交还。
     */
    private fun syncShelfBridge() {
        val visible = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && !shelfHidden
        if (AppConfig.shelfParallaxEnabled && visible) {
            acquireShelfBridge()
        } else {
            releaseShelfBridge()
        }
    }

    /**
     * 申领桥：先按当前屏幕方向写基准，再上牌。
     * 兜底：销毁路径之后 requireContext / requireActivity 可能已解挂抛 IllegalStateException；
     * 申领只在裁决入口判 visible=true 时到达（生命周期仍 attached），这里再用可空属性取一次，
     * 拿不到 context 就放弃本轮申领——不抛异常，也不静默降级成永久失桥：
     * 回到可见路径会由 onResume / onHiddenChanged 再走裁决补申领。
     */
    private fun acquireShelfBridge() {
        val ctx = context ?: return
        runCatching {
            val rotation = activity?.windowManager?.defaultDisplay?.rotation ?: 0
            GyroBridge.setDisplayRotation(rotation)
            GyroBridge.acquire(HOST_SHELF, ctx)
        }
    }

    /** 摘牌：只交宿主身份串，不触碰 Context / Activity；桥侧未上牌 release 为幂等空操作，可重复调用。 */
    private fun releaseShelfBridge() = GyroBridge.release(HOST_SHELF)

    companion object {
        /** N5 持牌标识：与地图 / 沙盘宿主区分，release 只摘自己的牌，不连带他人。 */
        private const val HOST_SHELF = "shelf"
    }

    private fun openImport() {
        startActivity<ImportBookActivity>()
    }

    private fun deleteBook(ui: ShelfBookUi) {
        val book = resolveBook(ui) ?: return
        // 删除失败兜底：Room 抛错（磁盘满 / 库损坏）不能静默——否则卡片点掉又弹回、用户不知为何。
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            runCatching { appDb.bookDao.delete(book) }
                .onFailure {
                    AppLog.put("落文删书失败\n${it.localizedMessage}", it)
                    launch(Dispatchers.Main) { toastOnUi("删除失败：${it.localizedMessage ?: "未知原因"}") }
                }
        }
    }

    /** 展示模型 → 书架实体：先按 bookUrl，再按书名 + 作者兜底（与 openBook 同一口径）。 */
    private fun resolveBook(ui: ShelfBookUi): Book? =
        books.firstOrNull { it.bookUrl == ui.id }
            ?: books.firstOrNull { it.name == ui.title && it.author == ui.author }

    /** 置顶：order 取当前最小值再减 1，排到书架最前（既有 order 排序口径，见 BookDao.updateOrder）。 */
    private fun pinBook(ui: ShelfBookUi) {
        val book = resolveBook(ui) ?: return
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                appDb.bookDao.updateOrder(book.bookUrl, appDb.bookDao.minOrder - 1)
            }.onFailure {
                AppLog.put("落文置顶失败\n${it.localizedMessage}", it)
                launch(Dispatchers.Main) { toastOnUi("置顶失败：${it.localizedMessage ?: "未知原因"}") }
            }.onSuccess {
                launch(Dispatchers.Main) { toastOnUi("已置顶") }
            }
        }
    }

    /** 导出批注集：收集划线 / 书签 / 心得批注落盘分享；空集或落盘失败回落纯文本复制，不伪造成功。 */
    private fun exportAnnotations(ui: ShelfBookUi) {
        val book = resolveBook(ui) ?: return
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val result = AnnotationSetExporter.export(requireContext(), book)
            if (result.uri != null) {
                AnnotationSetExporter.share(requireContext(), result)
                launch(Dispatchers.Main) { toastOnUi("批注集已导出：${result.entryCount} 条") }
            } else {
                val highlights = appDb.bookHighlightDao.getByBook(book.bookUrl)
                val bookmarks = appDb.bookmarkDao.getByBook(book.name, book.author)
                val memo = appDb.bookMemoDao.get(book.bookUrl)?.content.orEmpty()
                requireContext().sendToClip(
                    AnnotationSetExporter.plainText(book, highlights, bookmarks, memo),
                )
                launch(Dispatchers.Main) { toastOnUi(result.failure ?: "批注集导出失败，文字已复制") }
            }
        }
    }

    /** 多选集合翻转：在册摘除，不在册加入；返回新集合，不改原集（X101 三类芯片选中位共用）。 */
    private fun <T> Set<T>.toggle(item: T): Set<T> =
        if (item in this) this - item else this + item
}
