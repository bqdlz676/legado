// 书架页入口 Composable：本文件只保留主屏装配与其私有辅助件；
// 页眉动作 / 网格 / 状态兜底 / 搜索浮层已按块拆到同包兄弟文件，纯搬移未改行为。
package io.legado.app.ui.main.bookshelf

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.ui.components.effect.InkExplosion
import io.legado.app.ui.book.search.SourceCompareSheet
import io.legado.app.core.compute.card.ShareCardBackground
import io.legado.app.ui.book.read.sharecard.ShareCardInput
import io.legado.app.ui.book.read.sharecard.ShareCardPreviewSheet
import io.legado.app.ui.book.read.sharecard.ShareWatermarkConfig
import io.legado.app.ui.main.search.SearchComposition
import io.legado.app.ui.main.search.SearchMatcher
import io.legado.app.ui.main.search.SearchQueryCap
import io.legado.app.ui.main.search.SearchResultItem
import io.legado.app.ui.main.search.SourceCompareEntry
import io.legado.app.ui.main.search.SearchTokens
import io.legado.app.ui.main.search.SearchUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * 落文 · U4 书架页入口 Composable（切片-10）。
 *
 * 纯展示层：书籍数据、数据库订阅、跳转动作由接入层（Fragment / ViewModel）注入，
 * 本子任务只负责画面、动效、状态兜底。共享导航接线留主控统一 merge。
 *
 * @param state 组件状态机（五态 + 离线）
 * @param books 已换算好的展示模型列表
 * @param newBookCount 顶部横幅「发现 N 本新书」计数
 * @param onOpenBook 点开书卷
 * @param onImport 导入本地书 / 书单
 * @param onDeleteBook 卡片碎墨消散后的删除回调
 * @param onRetry 错误态重试
 * @param searchUiState 既有搜索栈整页态（历史 / 热门 / 联网结果 / 分页），浮层只读
 * @param searchRequest 跨页检索请求（发现页 / 书详情 / 书源管理 / 分享等改道投递）；
 *  非空时打开浮层并回填初始词 / 作用域，序号变化重复触发
 * @param onAttachSearch 浮层打开时挂接搜索 ViewModel（幂等），透传初始词 / 作用域
 * @param onDetachSearch 浮层关闭时释放搜索 ViewModel 的双路流收集并暂停检索模型；
 *  仅在「曾打开过」之后的关闭分支触发，首帧关闭态不调用
 * @param onQueryChange 输入词变化（透传检索栈 QueryChange）
 * @param onSubmitSearch 提交检索（回车 / 词条点选）
 * @param onPickHistory 点选历史 / 热门词条
 * @param onRemoveHistory 删除单条历史
 * @param onClearHistory 清空全部历史
 * @param onClearQuery 清空关键词并复位分页态
 * @param onOpenSearchItem 点开一条检索结果（本地书卷 / 书源未藏书卷分流）
 * @param onRetrySearch 离线 / 失败态重试
 * @param onLoadMore 滚动到底加载下一页
 * @param onRetryLoadMore 分页失败脚注重试
 */
@Composable
fun BookshelfScreen(
    state: ShelfState,
    books: List<ShelfBookUi>,
    newBookCount: Int,
    onOpenBook: (ShelfBookUi) -> Unit,
    onImport: () -> Unit,
    onDeleteBook: (ShelfBookUi) -> Unit,
    onRetry: () -> Unit,
    searchUiState: SearchUiState,
    searchRequest: ShelfSearchRequest? = null,
    onAttachSearch: (String?, String?) -> Unit,
    onDetachSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onPickHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearQuery: () -> Unit,
    onOpenSearchItem: (SearchResultItem) -> Unit,
    onRetrySearch: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    // 长按卡片打开换源半屏（X22）：回调把书卷交给宿主，宿主向搜索栈索取同书多源对比状态。
    onOpenCompare: (ShelfBookUi) -> Unit = {},
    // 半屏点选某源：宿主按选中条目接既有读书 / 书详情链路。
    onPickCompare: (SourceCompareEntry) -> Unit = {},
    // 半屏遮罩 / 返回键关闭。
    onDismissCompare: () -> Unit = {},
    // X48 书摘卡：预览确认后走主导出链；回传入参与当前水印配置与背景档，宿主起协程落盘分享。
    onExportCard: (ShareCardInput, ShareWatermarkConfig, ShareCardBackground) -> Unit = { _, _, _ -> },
    // X48 书摘卡纯文本兜底：复制四要素到剪贴板，宿主收口。
    onCopyCardPlain: (ShareCardInput) -> Unit = {},
    // 置顶：把本排到书架最前（宿主回调落库）。
    onPinBook: (ShelfBookUi) -> Unit = {},
    // 导出批注集：收集本划线 / 批注 / 书签导出批注集（宿主回调落盘分享）。
    onExportAnnotations: (ShelfBookUi) -> Unit = {},
    // 输入停顿后的自动检索（切片-13「输入时下方渐显结果列表」）：与回车提交分开，
    // 自动检索不写搜索历史，避免打字中间态把历史冲掉。
    onAutoSearch: () -> Unit = {},
    // R35 阅读留痕统计页入口：页眉印信拉起统计屏；纯跳转回调，屏内不碰统计数据。
    onOpenStats: () -> Unit = {},
    // R35 军图聚合半屏入口：页眉印信拉起舆图 / 战役 / 星象 / 纪年中枢；纯跳转回调，屏内不碰各页数据。
    onOpenGallery: () -> Unit = {},
    // R35 分组管理半屏入口：页眉「组」印拉起分组 CRUD / 移书面板；纯跳转回调，屏内不碰分组数据。
    onOpenGroups: () -> Unit = {},
    // 同步入口：页眉同步环；云端同步链路未落地前，宿主回调只弹未开启提示（见 ShelfSyncGate）。
    onSync: () -> Unit = {},
    scrollTopSignal: Int = 0,
    // Q441 陀螺仪视差开关由宿主供给（偏好读写在 InkShelfFragment，本屏零 AppConfig 依赖：
    // 快照测试无 Application 初始化，本屏直接读偏好会连带整类静态初始化失败）。
    parallaxEnabled: Boolean = true,
    onPersistParallax: (Boolean) -> Unit = {},
    // U4 网络真源：由宿主观察者下发（断 / 恢复即时生效）。空架在断网时走 Offline 变体文案，
    // 但状态仍报 EMPTY（见 ShelfStateDeriver 优先级），本参数只影响空态卡用哪个变体与文案。
    networkAvailable: Boolean = true,
    // R41 本地筛选：筛选态 + 三类 facet 由宿主现算注入；回调翻转选中位 / 一键复位。屏内不订阅数据库。
    filterState: ShelfFilterState = ShelfFilterState(),
    statusFacets: List<ShelfStatusFacet> = emptyList(),
    groupFacets: List<ShelfGroupFacet> = emptyList(),
    sourceFacets: List<ShelfSourceFacet> = emptyList(),
    rawBookCount: Int = 0,
    onShelfQueryChange: (String) -> Unit = {},
    onToggleShelfStatus: (ShelfReadStatus) -> Unit = {},
    onToggleShelfGroup: (Long) -> Unit = {},
    onToggleShelfSource: (String) -> Unit = {},
    onClearShelfFilter: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyGridState()
    // 书架首帧打点：与启动页 SPLASH_FIRST_FRAME 配对，对账「首帧 → 书架可见」分段耗时；
    // 幂等，只记首次组合时刻，不随书目 / 筛选重建重复打点。
    LaunchedEffect(Unit) {
        io.legado.app.ui.perf.AppStartupTrace.mark(io.legado.app.ui.perf.AppStartupTrace.Mark.SHELF_FIRST_FRAME)
    }
    // 装配层信号：书目集合每变一次，用真实书目与数量触发一次 shelf 域状态机；只打点不改序。
    LaunchedEffect(books.size, books.firstOrNull()?.id) {
        io.legado.app.assembly.HostSignals.shelfBooks(books.map { it.title })
    }
    // 外部回顶指令（双击底部书柜 tab）：信号自增后滚回首项；首帧 0 不触发。
    LaunchedEffect(scrollTopSignal) {
        if (scrollTopSignal > 0) listState.animateScrollToItem(0)
    }
    // 列表滚动驱动的 camera parallax：卡片随滚动微前倾
    val parallax by remember(listState) {
        derivedStateOf {
            (listState.firstVisibleItemScrollOffset / 500f).coerceIn(0f, 1f)
        }
    }

    // S-10 减少动效闸：系统动画关闭 / 皮肤 reduced 任一成立，前倾与墨粉层整体关闭。
    // 为什么在屏内自读：壳槽未把 reduceMotion 透传给书架 Fragment（见 ShelfMotionGate 注释）。
    val reduceMotion = rememberShelfReduceMotion()
    // S-10 滚动速度前倾：一页共享一对归一化倾角；reduce-motion 下状态强制归零、不开轮询。
    val scrollTilt = rememberShelfScrollTiltState(listState, enabled = !reduceMotion)
    // S-10 墨粉档位：核数 / 堆容量静态兜底；档位决定背景墨粉粒数上限。
    val dustTier = rememberShelfDustTier()

    // 当日月相：整屏解析一次再透传书封徽记与隔板刻度，避免每张封面重复查注册表；缺件槽位自隐不崩、不占位。
    val today = remember { LocalDate.now() }
    val moonPhase = remember(today) { resolveShelfMoonPhase(today) }

    // Q441 陀螺仪视差：全页共享一对平滑 pitch/roll；开关初值来自宿主偏好，热改由回调落盘。
    var parallaxOn by remember(parallaxEnabled) { mutableStateOf(parallaxEnabled) }
    val parallaxState = rememberShelfParallaxState(enabled = parallaxOn)
    val parallaxScope = rememberCoroutineScope()
    var parallaxResumeJob by remember { mutableStateOf<Job?>(null) }
    // 手指滑动期间暂停视差，松手 400ms 后恢复：防手势与陀螺仪同时作用产生抖动。
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            parallaxResumeJob?.cancel()
            parallaxState.setTouchPaused(true)
        } else {
            parallaxResumeJob = parallaxScope.launch {
                delay(ShelfParallaxTokens.RESUME_DELAY_MS)
                parallaxState.resumeFromTouch()
            }
        }
    }
    val onToggleParallax: () -> Unit = {
        val next = !parallaxOn
        parallaxOn = next
        onPersistParallax(next)
    }

    var bannerDismissed by remember { mutableStateOf(false) }
    // 墨爆粒子触发：导入回调点燃一轮爆发；序号自增，0 为初始静默态。
    // 只在回调处挂触发，不改书架结构；爆发层浮于内容之上，不消费触摸事件。
    var inkBurstTrigger by remember { mutableIntStateOf(0) }
    val shelfOnImport: () -> Unit = {
        inkBurstTrigger++
        onImport()
    }
    // X48 书架条目动作菜单在场条目；null 菜单不组合。
    var actionTarget by remember { mutableStateOf<ShelfBookUi?>(null) }
    // X48 书摘卡预览入参快照；null 预览半屏不组合。
    var previewInput by remember { mutableStateOf<ShareCardInput?>(null) }
    // D25：书架页下拉搜索浮层开合状态（F-13，纯 JVM 状态机）；检索整页态（历史 / 热门 /
    // 联网结果 / 分页）由既有搜索栈 [SearchUiState] 单源供给，浮层不另立第二套检索状态。
    // 浮层状态走 rememberSaveable：旋转 / 深色切换 / 分屏重排是配置变更，remember 会把它清回关闭态，
    // 用户刚输入的检索词连同结果一起消失。保存 stage + query 两项即可，其余派生值随重组重算。
    var searchState by rememberSaveable(stateSaver = ShelfSearchStateSaver) {
        mutableStateOf(ShelfSearch.closed)
    }
    // R41：本地筛选面板开合态（仅画面层；查询词与三类选中位归宿主 filterState，会话内保留，不落盘）。
    var filterPanelOpen by remember { mutableStateOf(false) }
    // 藏书印半屏开合态：仅画面层持有；桥由本屏 remember 后注入半屏，半屏与落印拖拽共读同一座桥，不跨层接 VM。
    var sealSheetOpen by remember { mutableStateOf(false) }
    val sealBridge = remember { BooksealBridge() }
    // NAV-NEG-01 负反馈桥：长按「不再推荐」登记 / 撤销 / 生效查询经此落本地册；回调恒非空，
    // 半屏层按可空入参决定条目进场；存储件内存态缓存由桥内复用，屏内不另建册。
    val feedbackBridge = rememberShelfFeedbackBridge()
    // 分区推导按状态记忆：每敲一字整屏重组一次，不记忆就让 bodyOf 在每次重组重跑一遍，
    // 面板里几十个派生分支也跟着重算（纯函数但非零成本）；key 用两个真源，语义不变。
    val overlayBody = remember(searchState, searchUiState) {
        ShelfSearch.bodyOf(searchState, searchUiState)
    }
    // 浮层首次打开时挂接既有搜索 ViewModel（首建检索模型 + 历史 / 热门双路流订阅）；
    // 重复打开走 VM 的 attach 幂等分支，不重建模型、不重复订阅。关闭分支在「曾打开过」
    // 之后才释放收集：首帧关闭态不触发 detach，避免冷启空挂接后立刻被取消。
    var hasOpenedOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(searchState.isOpen) {
        // 守卫分支判定收成纯函数 [ShelfSearch.overlayTransition]；本 effect 只按结果派发回调。
        val transition = ShelfSearch.overlayTransition(searchState.isOpen, hasOpenedOverlay)
        hasOpenedOverlay = transition.hasOpened
        when (transition.action) {
            ShelfSearch.LifecycleAction.Attach -> onAttachSearch(null, null)
            ShelfSearch.LifecycleAction.Detach -> onDetachSearch()
            ShelfSearch.LifecycleAction.Idle -> Unit
        }
    }
    // 跨页检索改道：外部页面带词 / 作用域投递请求时打开浮层、回填关键词；
    // 初始词非空由 VM.attach 内部自动提交检索，这里不重复 submit。
    LaunchedEffect(searchRequest?.seq) {
        val request = searchRequest ?: return@LaunchedEffect
        // 装配层信号：跨页带词进来也算一次真实搜索事件，用真实词与当前命中数触发搜索域 host。
        io.legado.app.assembly.HostSignals.searchQuery(
            request.key.orEmpty(),
            searchUiState.visibleResults.size,
        )
        searchState = ShelfSearch.updateQuery(
            ShelfSearch.open(searchState),
            request.key.orEmpty(),
        )
        onAttachSearch(request.key, request.scope)
    }

    // 输入即查：每次输入都重启计时器（LaunchedEffect key = 查询词），停手 [SearchTokens.QUERY_DEBOUNCE_MS]
    // 后发一次检索；与上次自动检索同词不重发（删字再打回同一词不白跑）。
    var lastAutoQuery by remember { mutableStateOf("") }
    var lastAutoAt by remember { mutableStateOf(0L) }
    // 组词态（拼音 / 手写候选未上屏）：组词中不发自动检索，否则「sh」「shi」会被当成真词打满全源。
    var queryComposing by remember { mutableStateOf(false) }
    var prevComposing by remember { mutableStateOf(false) }
    LaunchedEffect(searchState.isOpen, searchState.query, queryComposing) {
        if (!searchState.isOpen) return@LaunchedEffect
        val typed = searchState.query
        // 组词收起的那一帧把计时基准重置为「现在」：组词期间累计的时间不能算作已停手 300ms，
        // 否则松开候选的瞬间就发请求，等于没去抖。
        if (SearchComposition.restartWindowOnCompositionEnd(prevComposing, queryComposing)) {
            lastAutoAt = System.currentTimeMillis()
        }
        prevComposing = queryComposing
        if (SearchMatcher.normalize(typed).isEmpty()) {
            // 清空输入：下一次输入同一个词仍应触发检索，账目归零。
            lastAutoQuery = ""
            return@LaunchedEffect
        }
        if (queryComposing) return@LaunchedEffect
        delay(SearchTokens.QUERY_DEBOUNCE_MS)
        val now = System.currentTimeMillis()
        if (SearchComposition.shouldAutoSearch(queryComposing, typed, lastAutoQuery, now - lastAutoAt)) {
            lastAutoQuery = SearchMatcher.normalize(typed)
            lastAutoAt = now
            onAutoSearch()
        }
    }

    // 系统返回键：换源半屏优先收口；半屏关闭后再交搜索浮层与主壳槽位返回决策。
    // 后注册者先消费，因此半屏分支单独注册在浮层分支之前。
    val compareOpen = searchUiState.compareSheet != null
    // 浮层收口单一口径：先把开合状态机归到关闭态，再清关键词并复位分页；返回键、浮层关闭键、
    // 点选条目三条出口共用同一闭包，避免各处手抄两句导致顺序或语义漂移。
    val closeOverlay: () -> Unit = {
        searchState = ShelfSearch.close(searchState)
        onClearQuery()
    }
    BackHandler(enabled = compareOpen) {
        onDismissCompare()
    }
    BackHandler(enabled = searchState.isOpen && !compareOpen) {
        closeOverlay()
    }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        // Mica 背景层：纸白 + 暖金磨砂染 + 顶部受光 + 颗粒（R-S-1685；Android 近似 FrostMaterial）。
        ShelfMicaBackdrop(Modifier.fillMaxSize())

        // 底部金色微粒场（衬在卡片下层，不遮挡文字）；reduce-motion 下随动效闸整层关闭。
        // 浮层打开时停粒子：视觉焦点在面板上，底层金粒继续跑既抢注意力又白烧帧；
        // 关闭浮层自动恢复，不改观感设计（粒数 / 亮度 / 轨迹一律不变，只是暂停）。
        GoldParticleField(
            modifier = Modifier.fillMaxSize(),
            enabled = !reduceMotion && !searchState.isOpen,
        )

        // S-10 墨粉底尘层：池化墨色微粒，档位分数量；reduce-motion 下整层不组合（见 ShelfDustField）。
        ShelfDustField(
            modifier = Modifier.fillMaxSize(),
            enabled = !reduceMotion && !searchState.isOpen,
            tier = dustTier,
        )

        // 导入墨爆粒子：浮于内容上层，只在爆发轮次内绘制；reduce-motion 下随动效闸整层不组合。
        // 一次性短反馈，不挂搜索浮层暂停闸（爆发结束即自隐，不抢面板视线）。
        if (!reduceMotion) {
            InkExplosion(
                trigger = inkBurstTrigger,
                modifier = Modifier.fillMaxSize(),
            )
        }

        when (state) {
            ShelfState.INIT_LOADING -> SkeletonShelf()

            ShelfState.ERROR -> StateFallback(
                title = "卷册读取失败",
                sub = "书架数据没能取回来，可重试一次",
                actionText = "重试",
                onAction = onRetry,
                gate = shelfGateOf(ShelfState.ERROR, recoveryEntry = true),
            )

            ShelfState.DISABLED -> StateFallback(
                title = "书架暂不可用",
                sub = "权限或存储尚未就绪，稍后再试",
                actionText = "",
                onAction = null,
                gate = shelfGateOf(ShelfState.DISABLED, recoveryEntry = false),
            )

            ShelfState.OFFLINE -> OfflineShelf(
                listState = listState,
                books = books,
                moonPhase = moonPhase,
                parallax = parallax,
                parallaxState = parallaxState,
                parallaxOn = parallaxOn,
                onToggleParallax = onToggleParallax,
                scrollTilt = scrollTilt,
                reduceMotion = reduceMotion,
                onOpenBook = onOpenBook,
                onDeleteBook = onDeleteBook,
                onImport = shelfOnImport,
                onActionMenu = { actionTarget = it },
                onSearch = {
                    // D27 长按放大镜出现：极轻玻璃嗡鸣；浮层收起为无声项，不挂关闭音。
                    InkSoundPool.play(SfxAssetKeys.SFX_MAGNIFIER)
                    searchState = ShelfSearch.open(searchState)
                },
                onRetry = onRetry,
                onOpenStats = onOpenStats,
                onOpenGallery = onOpenGallery,
                onOpenGroups = onOpenGroups,
                onOpenSeal = { sealSheetOpen = true },
                onSync = onSync,
                // R41 本地筛选面板开合与条件回调，直透宿主持有态。
                filterPanelOpen = filterPanelOpen,
                onToggleFilterPanel = { filterPanelOpen = !filterPanelOpen },
                filterState = filterState,
                statusFacets = statusFacets,
                groupFacets = groupFacets,
                sourceFacets = sourceFacets,
                rawBookCount = rawBookCount,
                onShelfQueryChange = onShelfQueryChange,
                onToggleShelfStatus = onToggleShelfStatus,
                onToggleShelfGroup = onToggleShelfGroup,
                onToggleShelfSource = onToggleShelfSource,
                onClearShelfFilter = onClearShelfFilter,
            )

            else -> ShelfGrid(
                listState = listState,
                books = books,
                moonPhase = moonPhase,
                parallax = parallax,
                parallaxState = parallaxState,
                parallaxOn = parallaxOn,
                onToggleParallax = onToggleParallax,
                scrollTilt = scrollTilt,
                reduceMotion = reduceMotion,
                bannerDismissed = bannerDismissed,
                newBookCount = newBookCount,
                onBannerDismiss = { bannerDismissed = true },
                onImport = shelfOnImport,
                onOpenBook = onOpenBook,
                onDeleteBook = onDeleteBook,
                onActionMenu = { actionTarget = it },
                onSearch = {
                    // D27 长按放大镜出现：极轻玻璃嗡鸣；浮层收起为无声项，不挂关闭音。
                    InkSoundPool.play(SfxAssetKeys.SFX_MAGNIFIER)
                    searchState = ShelfSearch.open(searchState)
                },
                onRetry = onRetry,
                networkAvailable = networkAvailable,
                onOpenStats = onOpenStats,
                onOpenGallery = onOpenGallery,
                onOpenGroups = onOpenGroups,
                onOpenSeal = { sealSheetOpen = true },
                onSync = onSync,
                // R41 本地筛选面板开合与条件回调，直透宿主持有态。
                filterPanelOpen = filterPanelOpen,
                onToggleFilterPanel = { filterPanelOpen = !filterPanelOpen },
                filterState = filterState,
                statusFacets = statusFacets,
                groupFacets = groupFacets,
                sourceFacets = sourceFacets,
                rawBookCount = rawBookCount,
                onShelfQueryChange = onShelfQueryChange,
                onToggleShelfStatus = onToggleShelfStatus,
                onToggleShelfGroup = onToggleShelfGroup,
                onToggleShelfSource = onToggleShelfSource,
                onClearShelfFilter = onClearShelfFilter,
            )
        }

        // D25：下拉搜索浮层盖在书架上层；点 scrim / 下滑 / 选书后收起。
        if (overlayBody != ShelfSearch.OverlayBody.HIDDEN) {
            ShelfSearchOverlay(
                body = overlayBody,
                query = searchState.query,
                search = searchUiState,
                onQueryChange = { raw ->
                    // 输入层同口径截断：框里显示的词 = 真正被检索的词，不让「打了 200 字只搜前 50 字」
                    // 这种画面与行为错位出现（截断口径单源 SearchQueryCap）。
                    val typed = if (SearchQueryCap.accepts(raw)) raw else raw.take(SearchTokens.QUERY_MAX_LEN)
                    searchState = ShelfSearch.updateQuery(searchState, typed)
                    onQueryChange(typed)
                },
                onCompositionChange = { queryComposing = it },
                onSubmit = onSubmitSearch,
                onClose = {
                    closeOverlay()
                },
                onPickHistory = { key ->
                    // 点选历史 / 热门词条后先回填输入框本地态：否则检索已走被点词条，框内仍显示旧词，
                    // 画面与检索状态错位；空词 / 重复点选由 updateQuery 幂等归并，不崩不留白。
                    searchState = ShelfSearch.updateQuery(searchState, key)
                    onPickHistory(key)
                },
                onRemoveHistory = onRemoveHistory,
                onClearHistory = onClearHistory,
                onClearQuery = {
                    searchState = ShelfSearch.updateQuery(searchState, "")
                    onClearQuery()
                },
                onOpenItem = { item ->
                    onOpenSearchItem(item)
                    closeOverlay()
                },
                onRetry = onRetrySearch,
                onLoadMore = onLoadMore,
                onRetryLoadMore = onRetryLoadMore,
            )
        }

        // 换源半屏：挂在搜索浮层之上；遮罩点击 / 返回键关闭，点行回传选中条目接读书链路。
        // 半屏状态由搜索栈单源供给（compareSheet），书架屏不另立候选源状态。
        searchUiState.compareSheet?.let { sheet ->
            SourceCompareSheet(
                state = sheet,
                onPick = onPickCompare,
                onDismiss = onDismissCompare,
            )
        }

        // X48 条目动作菜单：长按卡片唤起；置顶 / 导出批注集 / 删除接宿主回调，书摘卡 / 换源对比接既有入口。
        actionTarget?.let { target ->
            ShelfCardActionSheet(
                visible = true,
                book = target,
                onPinBook = {
                    onPinBook(it)
                    actionTarget = null
                },
                onExportAnnotations = {
                    onExportAnnotations(it)
                    actionTarget = null
                },
                onShareCard = {
                    previewInput = shareInputOf(it)
                    actionTarget = null
                },
                onCompare = {
                    onOpenCompare(it)
                    actionTarget = null
                },
                onDeleteBook = {
                    onDeleteBook(it)
                    actionTarget = null
                },
                onNegativeFeedback = { book, reason ->
                    feedbackBridge.onFeedback(book, reason)
                    actionTarget = null
                },
                onUndoFeedback = { book ->
                    feedbackBridge.onUndo(book)
                    actionTarget = null
                },
                isSuppressed = feedbackBridge.isSuppressed,
                onDismiss = { actionTarget = null },
            )
        }

        // X48 书摘卡半屏实时预览：与阅读页同一件；导出 / 纯文本兜底回调上抛宿主收口。
        previewInput?.let { input ->
            ShareCardPreviewSheet(
                visible = true,
                input = input,
                watermark = ShareWatermarkConfig(enabled = true),
                onDismiss = { previewInput = null },
                onExport = { cfg, background -> onExportCard(input, cfg, background) },
                onCopyPlain = { onCopyCardPlain(input) },
            )
        }

        // 藏书印半屏：页眉「印」印信拉起；桥由本屏持有后注入半屏，开合态归本屏 remember 布尔。
        BooksealSheet(
            visible = sealSheetOpen,
            onDismiss = { sealSheetOpen = false },
            bridge = sealBridge,
        )
    }
}

/** 书架展示模型 → 书摘卡入参：书架无选中正文，正文位取章节标题兜底，进度进脚注。 */
private fun shareInputOf(ui: ShelfBookUi): ShareCardInput = ShareCardInput(
    bookTitle = ui.title,
    author = ui.author,
    chapterTitle = ui.chapterText,
    excerpt = ui.chapterText.ifBlank { ui.percentText },
    progressText = ui.percentText,
)

/**
 * 浮层状态 Saver：只存「开合档 + 原始查询词」两项。
 *
 * 为什么不用 autoSaver：`ShelfSearch.State` 是纯 JVM 数据类（ShelfSearch 不许 import Compose），
 * 不能在数据类上加 `@Parcelize`；而它只有两个可序列化字段，listSaver 比让它依赖 Android 更干净。
 */
private val ShelfSearchStateSaver = listSaver<ShelfSearch.State, String>(
    save = { listOf(it.stage.name, it.query) },
    restore = { saved ->
        val stage = runCatching { ShelfSearch.Stage.valueOf(saved[0]) }
            .getOrDefault(ShelfSearch.Stage.CLOSED)
        ShelfSearch.State(stage = stage, query = saved.getOrElse(1) { "" })
    },
)
