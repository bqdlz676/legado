package io.legado.app.ui.main.bookshelf

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.shelfColumnCount
import io.legado.app.ui.card.EmptyKind
import io.legado.app.ui.card.EmptyStateCard
import io.legado.app.ui.components.effect.InkExplosion
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui.components.resolveEventsAllowed
import io.legado.app.ui.components.compat.toVisualState
import io.legado.app.ui.book.search.SourceCompareSheet
import io.legado.app.ui.book.read.sharecard.ShareCardInput
import io.legado.app.ui.book.read.sharecard.ShareCardPreviewSheet
import io.legado.app.ui.book.read.sharecard.ShareWatermarkConfig
import io.legado.app.ui.main.bookshelf.search.SearchOverlayParams
import io.legado.app.ui.main.search.SearchDebounce
import io.legado.app.ui.main.search.SearchComposition
import io.legado.app.ui.main.search.SearchFallbackBody
import io.legado.app.ui.main.search.SearchHistoryPanel
import io.legado.app.ui.main.search.SearchLoadState
import io.legado.app.ui.main.search.SearchMatcher
import io.legado.app.ui.main.search.SearchQueryCap
import io.legado.app.ui.main.search.SearchLoadingDots
import io.legado.app.ui.main.search.SearchPagingState
import io.legado.app.ui.main.search.SearchResultItem
import io.legado.app.ui.main.search.SearchResultList
import io.legado.app.ui.main.search.SourceCompareEntry
import io.legado.app.ui.main.search.SearchTokens
import io.legado.app.ui.main.search.SearchUiState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import java.time.LocalDate

/**
 * B18：书架业务态 [ShelfState] → 墨触闸快照（纯函数，无副作用，普通 JVM 单测可断言）。
 *
 * 〔为什么书架不再自持第二套「能不能点」〕旧实现 ShelfState 不读契约 contentAlpha / eventsAllowed，
 * 按钮裸手势直达回调；本快照把业务态翻译成 [rememberInkGesture] 的入参，事件许可统一由手势闸 +
 * 契约枚举裁决，书架域不另立布尔。
 *
 * 口径对齐契约六态与 B17 分闸：
 *  - [ShelfState.INIT_LOADING] / [ShelfState.REFRESHING]：加载硬闸，禁点；
 *  - [ShelfState.DISABLED]：禁用硬闸，禁点；
 *  - [ShelfState.OFFLINE]：离线闸，容器本体禁点（契约 OFFLINE.eventsAllowed=false）；
 *  - [ShelfState.EMPTY]：空数据沿用旧口径可点（契约 EMPTY.eventsAllowed=true）；
 *  - [ShelfState.ERROR]：重试是错误恢复入口，[recoveryEntry] 时按 B17 独立入口放行自身点击；
 *  - [ShelfState.CONTENT]：常态放行。
 */
internal data class ShelfGate(
    val enabled: Boolean,
    val loading: Boolean,
    val empty: Boolean,
    val offline: Boolean,
    val standaloneInteractive: Boolean,
)

internal fun shelfGateOf(state: ShelfState, recoveryEntry: Boolean): ShelfGate = when (state) {
    ShelfState.INIT_LOADING, ShelfState.REFRESHING -> ShelfGate(
        enabled = false,
        loading = true,
        empty = false,
        offline = false,
        standaloneInteractive = false,
    )

    ShelfState.ERROR -> ShelfGate(
        enabled = true,
        loading = false,
        empty = false,
        offline = false,
        standaloneInteractive = recoveryEntry,
    )

    ShelfState.DISABLED -> ShelfGate(
        enabled = false,
        loading = false,
        empty = false,
        offline = false,
        standaloneInteractive = false,
    )

    ShelfState.OFFLINE -> ShelfGate(
        enabled = true,
        loading = false,
        empty = false,
        offline = true,
        standaloneInteractive = false,
    )

    ShelfState.EMPTY -> ShelfGate(
        enabled = true,
        loading = false,
        empty = true,
        offline = false,
        standaloneInteractive = false,
    )

    ShelfState.CONTENT -> ShelfGate(
        enabled = true,
        loading = false,
        empty = false,
        offline = false,
        standaloneInteractive = false,
    )
}

/**
 * 落文 · U4 书架页入口 Composable（切片-10）。
 *
 * 纯展示层：书籍数据、数据库订阅、跳转动作由接入层（Fragment / ViewModel）注入，
 * 本子任务只负责画面、动效、状态兜底。共享导航接线留主控统一 merge。
 *
 * @param state 组件状态机（六态 + 离线）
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
    // X48 书摘卡：预览确认后走主导出链；回传入参与当前水印配置，宿主起协程落盘分享。
    onExportCard: (ShareCardInput, ShareWatermarkConfig) -> Unit = { _, _ -> },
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
    // 藏书印半屏开合态：仅画面层持有；桥与印面状态归 [BooksealSheet] 内部 [BooksealBridge]，不跨层接 VM。
    var sealSheetOpen by remember { mutableStateOf(false) }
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
    BackHandler(enabled = compareOpen) {
        onDismissCompare()
    }
    BackHandler(enabled = searchState.isOpen && !compareOpen) {
        searchState = ShelfSearch.close(searchState)
        onClearQuery()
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
                onAction = {},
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
                refreshing = state == ShelfState.REFRESHING,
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
                    searchState = ShelfSearch.close(searchState)
                    onClearQuery()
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
                    searchState = ShelfSearch.close(searchState)
                    onClearQuery()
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
                onExport = { cfg -> onExportCard(input, cfg) },
                onCopyPlain = { onCopyCardPlain(input) },
            )
        }

        // 藏书印半屏：页眉「印」印信拉起；桥在 Sheet 内自持，开合态归本屏 remember 布尔。
        BooksealSheet(
            visible = sealSheetOpen,
            onDismiss = { sealSheetOpen = false },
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

@Composable
private fun ShelfGrid(
    listState: LazyGridState,
    books: List<ShelfBookUi>,
    /** 当日月相槽位：透传书封徽记与隔板刻度；缺件 null 由两处组件自隐。 */
    moonPhase: ShelfMoonPhase? = null,
    parallax: Float,
    parallaxState: ShelfParallaxState,
    parallaxOn: Boolean,
    onToggleParallax: () -> Unit,
    scrollTilt: ShelfScrollTiltState,
    reduceMotion: Boolean,
    bannerDismissed: Boolean,
    newBookCount: Int,
    refreshing: Boolean,
    onBannerDismiss: () -> Unit,
    onImport: () -> Unit,
    onOpenBook: (ShelfBookUi) -> Unit,
    onDeleteBook: (ShelfBookUi) -> Unit,
    onActionMenu: (ShelfBookUi) -> Unit,
    onSearch: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onOpenGallery: () -> Unit = {},
    onOpenGroups: () -> Unit = {},
    onOpenSeal: () -> Unit = {},
    modifier: Modifier = Modifier,
    networkAvailable: Boolean = true,
    // R41 本地筛选：开合态 + 筛选态 + 三类 facet + 条件回调，由主屏透传。
    filterPanelOpen: Boolean = false,
    onToggleFilterPanel: () -> Unit = {},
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
) {
    // 列数双因子：R-V-1386 屏宽档（≥360dp 三列 / 否则两列）；R-V-239/240/243 字号缩放档
    // （1.3x 两列、2.0x 单列并折叠作者名）。纯函数档位在 ShelfParams，NaN 兜底回落屏宽档。
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val fontScale = LocalDensity.current.fontScale
    val shelfColumns = shelfColumnCount(fontScale, screenWidthDp)

    // 书架隔板状态机接线：分组 facet 经桥翻译成隔板提案推给 core ShelfdividerHost；
    // 越界丢弃 / 厚度钳制 / 去重 / 折叠减薄规则全在 core，本层只转译、不就地改状态。
    val dividerBridge = remember { ShelfdividerBridge() }
    LaunchedEffect(groupFacets) {
        dividerBridge.dataReady(dividerBridge.specsOf(groupFacets))
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(shelfColumns),
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 16.dp,
            bottom = 28.dp,
        ),
        // R-V-1398 / R-S-932：卡片间距 cardGap 12dp，横纵同值（sp_24 是区块间距，不是卡片行距）。
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        verticalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
    ) {
        // 页眉：印信 + 书名 + 搜索入口 + 册数
        item(span = { GridItemSpan(maxLineSpan) }) {
            ShelfHeader(
                bookCount = books.size,
                onSearch = onSearch,
                parallaxOn = parallaxOn,
                parallaxAvailable = parallaxState.available,
                onToggleParallax = onToggleParallax,
                onOpenStats = onOpenStats,
                onOpenGallery = onOpenGallery,
                onOpenGroups = onOpenGroups,
                onOpenSeal = onOpenSeal,
                filterActive = filterState.active,
                onToggleFilter = onToggleFilterPanel,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }

        // 书架隔板月相刻度：页眉之下的通栏窄条，挂当日相位 + 最近节气；缺件整条自隐，不留空行。
        item(span = { GridItemSpan(maxLineSpan) }) {
            ShelfDividerMoonStrip(phase = moonPhase)
        }

        // R41：本地搜索 / 筛选面板（页眉展开条）；开合态在主屏持有，查询词与选中位归宿主 filterState。
        if (filterPanelOpen) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ShelfFilterPanel(
                    query = filterState.query,
                    statusFacets = statusFacets,
                    groupFacets = groupFacets,
                    sourceFacets = sourceFacets,
                    rawCount = rawBookCount,
                    resultCount = books.size,
                    onQueryChange = onShelfQueryChange,
                    onToggleStatus = onToggleShelfStatus,
                    onToggleGroup = onToggleShelfGroup,
                    onToggleSource = onToggleShelfSource,
                    onClearFilter = onClearShelfFilter,
                )
            }
        }

        // Y-04 每日一诗：挂书架页眉之下；语料缺件 / 解析失败由卡片内兜底诗占位，不留空白卡。
        item(span = { GridItemSpan(maxLineSpan) }) {
            DailyPoemCard(modifier = Modifier.padding(bottom = 4.dp))
        }

        // 顶部横幅：发现 N 本新书 · 导入（可右滑关闭）
        if (!bannerDismissed) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                NewBookBanner(
                    newBookCount = newBookCount,
                    onImport = onImport,
                    onDismiss = onBannerDismiss,
                )
            }
        }

        if (refreshing) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                RefreshingIndicator()
            }
        }

        if (books.isEmpty()) {
            if (!refreshing) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    // R41 空态分支：全架为空 → 既有空架导入出口；架上有书但筛选零命中 → 说明 + 清除筛选。
                    // 两类空态分开呈现，不把「搜不到」混成「没书」；空架时即便有查询词也不落筛选空态。
                    if (rawBookCount == 0) {
                        // 空架变体跟网络态走：断网时给 Offline 断环 + 本地册数（0 本也如实说），
                        // 但状态机仍为 EMPTY，导入出口可用。
                        EmptyShelf(
                            onImport = onImport,
                            onRetry = onRetry,
                            offline = !networkAvailable,
                            bookCount = books.size,
                        )
                    } else if (filterState.active) {
                        ShelfFilterEmpty(
                            rawCount = rawBookCount,
                            onClear = onClearShelfFilter,
                        )
                    } else {
                        EmptyShelf(
                            onImport = onImport,
                            onRetry = onRetry,
                            offline = !networkAvailable,
                            bookCount = books.size,
                        )
                    }
                }
            } else {
                // 刷新中且暂无缓存：先铺骨架，不留白
                itemsIndexed(items = List(6) { it }) { _, _ ->
                    SkeletonCard()
                }
            }
            return@LazyVerticalGrid
        }

        itemsIndexed(items = books, key = { _, b -> b.id }) { index, book ->
            ShelfBookCard(
                book = book,
                index = index,
                columns = shelfColumns,
                moonPhase = moonPhase,
                parallax = parallax,
                parallaxState = parallaxState,
                scrollTiltX = scrollTilt.tiltX,
                scrollTiltY = scrollTilt.tiltY,
                reduceMotion = reduceMotion,
                onOpen = onOpenBook,
                onDelete = onDeleteBook,
                onActionMenu = onActionMenu,
            )
        }
    }
}

@Composable
private fun ShelfHeader(
    bookCount: Int,
    onSearch: () -> Unit,
    parallaxOn: Boolean,
    parallaxAvailable: Boolean,
    onToggleParallax: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenGroups: () -> Unit,
    onOpenSeal: () -> Unit = {},
    filterActive: Boolean = false,
    onToggleFilter: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // 朱砂印
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(ShelfTokens.textAccent),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = "藏",
                    style = TextStyle(
                        color = ShelfTokens.bgPage,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = ShelfTokens.serifTitle,
                    ),
                )
            }
            BasicText(
                text = "落文书架",
                style = TextStyle(
                    color = ShelfTokens.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = ShelfTokens.titleWeight,
                    fontFamily = ShelfTokens.serifTitle,
                ),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Q441：陀螺仪视差两态开关——暖金=开启随倾斜浮动，灰=关闭卡片静止；
            // 无传感器设备时置灰不可点（parallaxAvailable=false）。
            ParallaxToggleButton(
                active = parallaxOn,
                enabled = parallaxAvailable,
                onToggle = onToggleParallax,
            )
            // D25：搜索入口只开这一处（书架页下拉浮层），不再跳独立搜索页。
            SearchGlyphButton(onSearch)
            // R41：本地筛选面板开合；条件生效时「筛」印暖金高亮（filterActive）。
            FilterGlyphButton(filterActive, onToggleFilter)
            // R35 阅读留痕统计：页眉「痕」印拉起统计屏；无留痕由统计页自身空态承接。
            StatsGlyphButton(onOpenStats)
            // R35 军图聚合：页眉「图」印拉起舆图 / 战役 / 星象 / 纪年中枢半屏。
            GalleryGlyphButton(onOpenGallery)
            // R35 分组管理：页眉「组」印拉起分组 CRUD / 移书面板；无分组由面板自身空态承接。
            GroupManageGlyphButton(onOpenGroups)
            // 藏书印：页眉「印」印拉起藏书印半屏；印面 / 泥色 / 落印状态由 Sheet 内桥自持。
            SealGlyphButton(onOpenSeal)
            // Y-04 复习微标：开关关闭时组件自隐；无记录显示待复习 0，不崩。
            ReviewBadge()
            BasicText(
                text = "共 ${bookCount} 卷",
                style = TextStyle(
                    color = ShelfTokens.textTertiaryReadable,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
    }
}

/**
 * R41 页眉「筛」印：展开 / 收起本地筛选面板；条件生效（active）时暖金底高亮，
 * 未选回落绢帛面云金字。48dp 触控热区，读屏带开合语义与选中态描述。
 */
@Composable
private fun FilterGlyphButton(active: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(48.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onToggle() })
            }
            .semantics {
                contentDescription = "书架筛选"
                role = Role.Button
                stateDescription = if (active) "筛选生效中" else "未筛选"
                onClick(label = if (active) "收起筛选" else "展开筛选") {
                    onToggle()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (active) ShelfTokens.brandGold.copy(alpha = 0.14f) else ShelfTokens.bgSurface),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "筛",
                style = TextStyle(
                    fontFamily = ShelfTokens.serifTitle,
                    fontSize = 12.sp,
                    color = if (active) ShelfTokens.textAccent else ShelfTokens.brandGold,
                ),
            )
        }
    }
}

/**
 * R41 筛选零命中空态：架上有书但当前查询 / 条件无命中。复用既有 EmptyStateCard（NotFound 变体）
 * 承担「无结果」主视觉，下方挂既有 ShelfInkButton「清除筛选」一键复位；不新造空态视觉件。
 */
@Composable
private fun ShelfFilterEmpty(
    rawCount: Int,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = ComponentTokens.spaceBlock24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
    ) {
        EmptyStateCard(
            kind = EmptyKind.NotFound,
            detailText = "全架 $rawCount 卷中，没有符合当前搜索 / 筛选条件的书卷",
        )
        ShelfInkButton(text = "清除筛选", accent = true, onClick = onClear)
    }
}

/** 页眉放大镜按钮：古铜描边圆环 + 斜柄，墨触无 ripple。 */
@Composable
private fun SearchGlyphButton(onSearch: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            // 48dp 触控目标：可视字形 20dp 不变，热区按无障碍下限放大，指腹与读屏都能点中。
            .size(48.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onSearch() })
            }
            // 读屏语义：纯 Canvas 字形没有文本可读，必须显式给名称、角色与点击动作，
            // 否则 TalkBack 只会念「按钮」或干脆跳过，搜索入口对看不见的人等于不存在。
            .semantics {
                contentDescription = "搜索书架与书源"
                role = Role.Button
                onClick(label = "打开搜索") {
                    onSearch()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
            val ring = 6.dp.toPx()
            val stroke = 1.4.dp.toPx()
            val cx = center.x - ring * 0.25f
            val cy = center.y - ring * 0.25f
            drawCircle(
                color = ShelfTokens.brandCopper,
                radius = ring,
                center = androidx.compose.ui.geometry.Offset(cx, cy),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
            )
            val handle = androidx.compose.ui.geometry.Offset(
                cx + ring * 0.72f,
                cy + ring * 0.72f,
            )
            drawLine(
                color = ShelfTokens.brandCopper,
                start = handle,
                end = androidx.compose.ui.geometry.Offset(
                    handle.x + 5.dp.toPx(),
                    handle.y + 5.dp.toPx(),
                ),
                strokeWidth = stroke,
            )
        }
    }
}

/**
 * R35 页眉印信按钮通用槽：48dp 触控热区 + 20dp 圆角印面，与搜索 / 视差按钮同一套触控与语义口径。
 * 〔为什么收一个私有件〕三入口仅印文 / 配色 / 读屏名不同，手势与语义样板重复三遍必然漂移；
 * 共用槽内仍逐件给 contentDescription / 角色 / 点击动作，不吞读屏语义。
 *
 * @param seal 印面单字（宋体衬线）
 * @param tint 印字色，只取书架 token
 * @param description 读屏名称
 * @param actionLabel 读屏点击动作
 */
@Composable
private fun ShelfHeaderSealButton(
    seal: String,
    tint: androidx.compose.ui.graphics.Color,
    description: String,
    actionLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            // 48dp 触控目标：可视印面 20dp 不变，热区按无障碍下限放大，口径与搜索按钮一致。
            .size(48.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClick() })
            }
            .semantics {
                contentDescription = description
                role = Role.Button
                onClick(label = actionLabel) {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ShelfTokens.bgSurface),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = seal,
                style = TextStyle(
                    fontFamily = ShelfTokens.serifTitle,
                    fontSize = 12.sp,
                    color = tint,
                ),
            )
        }
    }
}

/** R35 阅读留痕统计入口：「痕」印，古铜描色；点击拉起统计页（无留痕空态在统计页内承接）。 */
@Composable
private fun StatsGlyphButton(onOpenStats: () -> Unit, modifier: Modifier = Modifier) {
    ShelfHeaderSealButton(
        seal = "痕",
        tint = ShelfTokens.brandCopper,
        description = "阅读留痕统计",
        actionLabel = "打开统计页",
        onClick = onOpenStats,
        modifier = modifier,
    )
}

/** R35 军图聚合入口：「图」印，暖金色；点击拉起舆图 / 战役 / 星象 / 纪年中枢半屏。 */
@Composable
private fun GalleryGlyphButton(onOpenGallery: () -> Unit, modifier: Modifier = Modifier) {
    ShelfHeaderSealButton(
        seal = "图",
        tint = ShelfTokens.brandGold,
        description = "军图舆图入口",
        actionLabel = "打开军图舆图",
        onClick = onOpenGallery,
        modifier = modifier,
    )
}

/** R35 分组管理入口：「组」印，暖金色；点击拉起分组 CRUD / 移书面板（无分组空态在面板内承接）。 */
@Composable
private fun GroupManageGlyphButton(onOpenGroups: () -> Unit, modifier: Modifier = Modifier) {
    ShelfHeaderSealButton(
        seal = "组",
        tint = ShelfTokens.brandGold,
        description = "书架分组管理",
        actionLabel = "打开分组管理",
        onClick = onOpenGroups,
        modifier = modifier,
    )
}

/** 藏书印入口：「印」印，朱砂色；点击拉起藏书印半屏（印面 / 泥色 / 落印在 Sheet 内经桥驱动）。 */
@Composable
private fun SealGlyphButton(onOpenSeal: () -> Unit, modifier: Modifier = Modifier) {
    ShelfHeaderSealButton(
        seal = "印",
        tint = ShelfTokens.textAccent,
        description = "藏书印",
        actionLabel = "打开藏书印",
        onClick = onOpenSeal,
        modifier = modifier,
    )
}

/**
 * Q441 视差开关按钮：右上角小「📱」两态——暖金=开启，云灰=关闭 / 无传感器置灰。
 * 为什么用 BasicText 字形：规格指定 📱 图标；配色只取书架 token，不用 Material 蓝紫。
 * @param enabled false（无传感器）时点击不响应，保持卡片静止，不报错。
 */
@Composable
private fun ParallaxToggleButton(
    active: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = when {
        active && enabled -> ShelfTokens.brandGold
        else -> ShelfTokens.textTertiary
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .pointerInput(enabled) {
                if (enabled) {
                    detectTapGestures(onTap = { onToggle() })
                }
            }
            .semantics {
                // 开关类控件的读屏口径：名称 + 角色 + 当前态 + 可点；状态用 stateDescription 表达，
                // 不用「📱」这类 emoji 代替语义（emoji 在不同 OEM 字形不一，且读屏会念成名不符实的物体）。
                contentDescription = "书架视差"
                role = Role.Switch
                stateDescription = if (active) "已开启" else "已关闭"
                if (enabled) {
                    onClick(label = if (active) "关闭" else "开启") {
                        onToggle()
                        true
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // 自绘倾角字形：一根竖轴 + 左右两条斜线（倾斜的卡片），与全站细线描边语言一致，不引位图与 emoji。
        androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
            val stroke = 1.4.dp.toPx()
            val cx = size.width / 2f
            val top = size.height * 0.22f
            val bottom = size.height * 0.78f
            val halfW = size.width * 0.26f
            val lean = size.width * 0.10f
            // 左右两条斜线（未倾斜 / 倾斜两态用倾角差表达，开启时更斜）
            val dx = if (active) lean else lean * 0.35f
            drawLine(
                color = tint,
                start = androidx.compose.ui.geometry.Offset(cx - halfW, top + dx),
                end = androidx.compose.ui.geometry.Offset(cx - halfW, bottom - dx),
                strokeWidth = stroke,
            )
            drawLine(
                color = tint,
                start = androidx.compose.ui.geometry.Offset(cx + halfW, top - dx),
                end = androidx.compose.ui.geometry.Offset(cx + halfW, bottom + dx),
                strokeWidth = stroke,
            )
        }
    }
}

/** 顶部横幅：发现 N 本新书 · 导入；右滑超过阈值即关闭。 */
@Composable
private fun NewBookBanner(
    newBookCount: Int,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableStateOf(0f) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .offset { IntOffset(offsetX.roundToInt(), 0) }
            .clip(RoundedCornerShape(12.dp))
            .background(ShelfTokens.bgSurface)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (offsetX > 120.dp.toPx()) onDismiss() else offsetX = 0f
                    },
                    onDragCancel = { offsetX = 0f },
                    onHorizontalDrag = { _, drag ->
                        offsetX = (offsetX + drag).coerceIn(0f, size.width.toFloat())
                    },
                )
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(ShelfTokens.brandGold, RoundedCornerShape(50)),
                )
                BasicText(
                    text = "发现 ${newBookCount} 本新书",
                    style = TextStyle(
                        color = ShelfTokens.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                )
            }
            ShelfInkButton(text = "导入", accent = true, onClick = onImport)
        }
    }
}

/**
 * 加载指示器（切片-15）：三个竖排云灰小点依次亮灭，600ms 循环，不放菊花。
 */
@Composable
private fun RefreshingIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shelf-refresh")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Restart),
        label = "shelf-refresh-dots",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        repeat(3) { index ->
            val phase = (sweep + index * 0.33f) % 1f
            val alpha = 0.25f + 0.75f * (1f - kotlin.math.abs(phase - 0.5f) * 2f)
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .padding(vertical = 3.dp)
                    .background(
                        ShelfTokens.brandGold.copy(alpha = alpha),
                        RoundedCornerShape(50),
                    ),
            )
        }
    }
}

/**
 * 空书架：D29 空态三变体卡（`ui/card/EmptyStateCard`）在本宿主的第一处真实接线。
 *
 * 为什么从自绘墨滴改成卡片：B28 判定给 `EmptyStateCard` 的退出信号就是「S-10 书架空 / 离线空架
 * 在 main 侧真实接线 → 转现役撤预留」；书架自己再画一套，等于把空态视觉留成第二源。
 * 册数 / 文案由宿主注入，卡里不写死。
 *
 * @param offline 断网下的空架：走 Offline 变体（朱砂断环 + 本地册数），仍有导入出口
 */
@Composable
private fun EmptyShelf(
    onImport: () -> Unit,
    onRetry: () -> Unit = {},
    offline: Boolean = false,
    bookCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = ComponentTokens.spaceBlock24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
    ) {
        EmptyStateCard(
            kind = if (offline) EmptyKind.Offline else EmptyKind.EmptyShelf,
            // R-V-1329：离线空架主按钮降级为次按钮（重试为文字按钮）；在线空架保留导入主按钮。
            // 契约 OFFLINE 事件闸不允许卡片内自绘按钮触发（eventsAllowed=false），重试次按钮挂宿主层，
            // 不走卡片契约闸；按钮回调即 onRetry（刷新书架）。
            onAction = if (offline) onRetry else onImport,
            actionLabel = if (offline) "重试" else "导入书卷",
            detailText = if (offline) "本地已有 $bookCount 本书可离线阅读" else null,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        if (offline) {
            // 离线次按钮：文字按钮（云灰二级字），R-V-1327 次按钮口径；宿主层渲染绕开 OFFLINE 事件闸。
            ShelfSecondaryTextButton(label = "重试", onClick = onRetry)
        }
    }
}

@Composable
private fun OfflineShelf(
    listState: LazyGridState,
    books: List<ShelfBookUi>,
    /** 当日月相槽位：与主屏同一槽位透传，离线架同样挂书封徽记与隔板刻度。 */
    moonPhase: ShelfMoonPhase? = null,
    parallax: Float,
    parallaxState: ShelfParallaxState,
    parallaxOn: Boolean,
    onToggleParallax: () -> Unit,
    scrollTilt: ShelfScrollTiltState,
    reduceMotion: Boolean,
    onOpenBook: (ShelfBookUi) -> Unit,
    onDeleteBook: (ShelfBookUi) -> Unit,
    onImport: () -> Unit,
    onActionMenu: (ShelfBookUi) -> Unit,
    onSearch: () -> Unit,
    onRetry: () -> Unit = {},
    onOpenStats: () -> Unit = {},
    onOpenGallery: () -> Unit = {},
    onOpenGroups: () -> Unit = {},
    onOpenSeal: () -> Unit = {},
    // R41 本地筛选：与主屏 / ShelfGrid 同一套透传参数；离线缓存书卷同样可按条件收窄。
    filterPanelOpen: Boolean = false,
    onToggleFilterPanel: () -> Unit = {},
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
    Column(modifier = modifier.fillMaxSize()) {
        // 离线提示条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp, 16.dp, 16.dp, 0.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ShelfTokens.bgOverlay)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(ShelfTokens.brandGold, RoundedCornerShape(50)),
            )
            BasicText(
                text = "离线中 · 仅显示本地缓存，暂不可联网更新",
                style = TextStyle(
                    // R78：遮罩落在浅纸背板上，前景改深墨（遮罩浅纸 5.55），不再压纸白（2.92 不达标）。
                    color = ShelfTokens.textPrimary,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
        if (books.isEmpty()) {
            // 离线且本地零缓存：Offline 变体如实报册数，同时保留导入出口（不允许空白态）。
            EmptyShelf(
                onImport = onImport,
                onRetry = onRetry,
                offline = true,
                bookCount = books.size,
                modifier = Modifier.padding(top = ComponentTokens.spaceBlock24),
            )
        } else {
            ShelfGrid(
                listState = listState,
                books = books,
                moonPhase = moonPhase,
                parallax = parallax,
                parallaxState = parallaxState,
                parallaxOn = parallaxOn,
                onToggleParallax = onToggleParallax,
                scrollTilt = scrollTilt,
                reduceMotion = reduceMotion,
                bannerDismissed = true,
                newBookCount = 0,
                refreshing = false,
                onBannerDismiss = {},
                onImport = onImport,
                onOpenBook = onOpenBook,
                onDeleteBook = onDeleteBook,
                onActionMenu = onActionMenu,
                onSearch = onSearch,
                onRetry = onRetry,
                onOpenStats = onOpenStats,
                onOpenGallery = onOpenGallery,
                onOpenGroups = onOpenGroups,
                onOpenSeal = onOpenSeal,
                filterPanelOpen = filterPanelOpen,
                onToggleFilterPanel = onToggleFilterPanel,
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
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StateFallback(
    title: String,
    sub: String,
    actionText: String,
    onAction: () -> Unit,
    gate: ShelfGate,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize().padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        // R-V-1393 / R-V-1331：整页级失败卡，宽 [ShelfTokens.FAILURE_PAGE_CARD_WIDTH_DP] 320dp——
        // cardRadius 圆角、shadowDefault 暖金阴影、1px 朱砂描边；卡内 type_16 标题位 + type_12 说明位 + 48dp 按钮位。纸底不变。
        Column(
            modifier = Modifier
                .width(ShelfTokens.FAILURE_PAGE_CARD_WIDTH_DP.dp)
                .drawBehind {
                    val radius = CardTokens.shadowDefaultElevation.toPx()
                    drawRoundRect(
                        color = CardTokens.shadowDefault,
                        topLeft = Offset(-radius, -radius),
                        size = Size(size.width + radius * 2f, size.height + radius * 2f),
                        cornerRadius = CornerRadius(CardTokens.cardRadius.toPx() + radius * 0.4f),
                    )
                }
                .clip(RoundedCornerShape(CardTokens.cardRadius))
                .background(CardTokens.cardPaper)
                .border(CardTokens.glassBorderWidth, CardTokens.cinnabar, RoundedCornerShape(CardTokens.cardRadius))
                .padding(ComponentTokens.spaceBlock24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = CardTokens.ink,
                    fontSize = CardTokens.text16,
                    fontWeight = ShelfTokens.titleWeight,
                    fontFamily = ShelfTokens.serifTitle,
                ),
            )
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = sub,
                style = TextStyle(
                    color = ShelfTokens.textSecondary,
                    fontSize = CardTokens.text12,
                    fontFamily = ShelfTokens.serifBody,
                    textAlign = TextAlign.Center,
                ),
            )
            if (actionText.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                ShelfInkButton(
                    text = actionText,
                    accent = true,
                    onClick = onAction,
                    enabled = gate.enabled,
                    loading = gate.loading,
                    empty = gate.empty,
                    offline = gate.offline,
                    standaloneInteractive = gate.standaloneInteractive,
                )
            }
        }
    }
}

/** 骨架屏：6 个 3:4 封面块（R-V-1392 / R-V-1330：3 列 × 2 行），骨架灰底 + 暖金斜光带 1.5s 扫过。 */
@Composable
private fun SkeletonShelf(modifier: Modifier = Modifier) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (screenWidthDp >= 360) 3 else 2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        verticalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
    ) {
        itemsIndexed(items = List(6) { it }) { _, _ -> SkeletonCard() }
    }
}

@Composable
private fun SkeletonCard(modifier: Modifier = Modifier) {
    // R-V-034 / R-S-936：骨架走 skeletonShade 基底 + skeletonBandAlpha 暖金光带，周期 skeletonBandPeriodMs；
    // 不再做整块呼吸透明度（那是上一代实现），光带扫过才是规格口径。
    val transition = rememberInfiniteTransition(label = "shelf-skeleton-band")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = CardTokens.skeletonBandPeriodMs),
            RepeatMode.Restart,
        ),
        label = "shelf-skeleton-band-x",
    )
    Box(
        modifier = modifier
            // R-V-1392：3:4 矩形（宽:高=3:4）；骨架尺寸与实际内容同高，加载完不跳一下。
            .aspectRatio(0.75f)
            .clip(RoundedCornerShape(CardTokens.cardRadius))
            .background(CardTokens.skeletonShade)
            .drawBehind {
                val bandWidth = size.width * 0.35f
                val x = sweep * (size.width + bandWidth) - bandWidth
                drawRoundRect(
                    color = CardTokens.warmGold.copy(alpha = CardTokens.skeletonBandAlpha),
                    topLeft = Offset(x, 0f),
                    size = Size(bandWidth, size.height),
                    cornerRadius = CornerRadius(CardTokens.cardRadius.toPx()),
                )
            },
    )
}

/**
 * 墨触按钮（InkButton 基类的 Compose 自绘版）：
 * 按下泛朱砂 0→8%、120ms 回落；不用 Material ripple。
 *
 * B18：点击一律走 [rememberInkGesture] 墨触闸，不再裸 [detectTapGestures]；
 * 许可由契约 [io.legado.app.ui.components.contract.ComponentVisualState.eventsAllowed]
 * 与 [resolveEventsAllowed] 裁决。不可点时底 / 字切云灰档并按 contentAlpha 压淡，
 * 不允许「看起来能点、点不动」的静默失效。
 */
@Composable
private fun ShelfInkButton(
    text: String,
    accent: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false,
    empty: Boolean = false,
    offline: Boolean = false,
    standaloneInteractive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val gesture = rememberInkGesture(
        enabled = enabled,
        loading = loading,
        empty = empty,
        offline = offline,
        standaloneInteractive = standaloneInteractive,
        onClick = onClick,
    )
    val visual = gesture.interaction.resolve().toVisualState()
    val eventsAllowed = resolveEventsAllowed(
        visual = visual,
        standaloneInteractive = standaloneInteractive,
        enabled = enabled,
        loading = loading,
    )
    val pressed = gesture.interaction.pressed
    val bg = when {
        !eventsAllowed -> ShelfTokens.bgSurface
        accent -> ShelfTokens.textAccent
        else -> ShelfTokens.bgSurface
    }
    val fg = when {
        !eventsAllowed -> ShelfTokens.textTertiary
        accent -> ShelfTokens.bgPage
        else -> ShelfTokens.textPrimary
    }
    Box(
        modifier = modifier
            .then(gesture.gestureModifier)
            // R-V-035 / R-S-945：按钮圆角 buttonRadius 20dp；最小高 48dp（tap_min），可视文字不贴边。
            .height(48.dp)
            .clip(RoundedCornerShape(CardTokens.buttonRadius))
            .background(bg)
            .alpha(visual.contentAlpha)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = fg,
                fontSize = 13.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
        if (pressed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(CardTokens.buttonRadius))
                    .background(ShelfTokens.textPrimary.copy(alpha = ShelfTokens.PRESS_ALPHA)),
            )
        }
    }
}

/**
 * 次按钮（文字按钮）：R-V-1327 次按钮口径，透明底 + 二级灰字，不描边不填充。
 * 挂宿主层使用：契约 OFFLINE 事件闸下卡片内按钮不触发，离线重试次按钮由宿主渲染绕开闸口。
 */
@Composable
private fun ShelfSecondaryTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    Box(
        modifier = modifier
            .then(gesture.gestureModifier)
            .clip(RoundedCornerShape(CardTokens.buttonRadius))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ShelfTokens.textSecondary,
                fontSize = 13.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
    }
}

/**
 * D25 · 书架页下拉搜索浮层（F-13）。
 *
 * 触发点：页眉放大镜；收起手势：点遮罩 / 面板下滑超阈值 / 选中结果。
 * 面板分区由 [ShelfSearch.bodyOf] 纯函数推导；历史 / 热门 / 联网结果 / 分页全部复用既有
 * 搜索栈单源（[SearchUiState] 与其 ViewModel），浮层不复制热门三元回落或翻页逻辑。
 * 结果列表自身是 LazyColumn，超面板高度可内部滚动到底并触发加载更多，不再设硬限高裁切。
 */
@Composable
private fun ShelfSearchOverlay(
    body: ShelfSearch.OverlayBody,
    query: String,
    search: SearchUiState,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    onPickHistory: (String) -> Unit,
    onRemoveHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onClearQuery: () -> Unit,
    onOpenItem: (SearchResultItem) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    // 组词态上报：宿主据此推迟自动检索（拼音候选未上屏时不算用户意图）；默认空实现便于预览与旧调用。
    onCompositionChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 下滑收起阈值：垂直拖拽位移超过 80dp 即关闭，未达阈值回弹（dragY 仅作阈值累计）。
    var dragY by remember { mutableStateOf(0f) }
    // 面板最大高度取外观参数单源的屏高比例；列表区在该高度内滚动，不再用固定 dp 限高裁切条目。
    //
    // 键盘避让：面板高度必须扣掉 IME 高度，否则键盘弹起时结果首条被压在键盘下、只能盲滑；
    // 同时留一个最小高度下限，避免小屏 + 大键盘把面板压成一条缝（下限内仍可滚动，不裁条目）。
    val density = LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val maxPanelHeight = minOf(
        screenHeightDp * SearchOverlayParams.MAX_HEIGHT_RATIO,
        (screenHeightDp - imeBottom)
            .coerceAtLeast(SearchOverlayParams.MIN_HEIGHT_DP.dp),
    )
    // 输入框自动聚焦：浮层一开即可打字，连贯「下拉 → 输入」两步（旧独立页的输入框默认聚焦口径）。
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    // 浮层离组合（点遮罩 / 下滑 / 返回键 / 选书）时清焦点并收键盘：不收会留一个不可见输入框继续吃 IME。
    DisposableEffect(Unit) {
        onDispose {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        // 半透明墨色遮罩：点按收起浮层。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ShelfTokens.bgOverlay)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { onClose() })
                },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxPanelHeight)
                .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                .background(ShelfTokens.bgSurface)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragY > 80.dp.toPx()) onClose()
                            dragY = 0f
                        },
                        onDragCancel = { dragY = 0f },
                        onVerticalDrag = { _, drag ->
                            dragY = (dragY + drag).coerceIn(0f, size.height.toFloat())
                        },
                    )
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // 用 TextFieldValue 而非 String：只有前者能拿到 composition 区间，从而判断「拼音/手写候选未上屏」。
                // 文本仍由宿主 query 单源持有，本地只暂存光标与组词区间；外部改词（点历史/跨页投词/清空）时同步回填。
                var fieldValue by remember {
                    mutableStateOf(TextFieldValue(query, TextRange(query.length)))
                }
                LaunchedEffect(query) {
                    if (fieldValue.text != query) {
                        fieldValue = TextFieldValue(query, TextRange(query.length.coerceIn(0, query.length)))
                    }
                }
                BasicTextField(
                    value = fieldValue,
                    onValueChange = { next ->
                        fieldValue = next
                        onCompositionChange(next.composition != null)
                        if (next.text != query) onQueryChange(next.text)
                    },
                    singleLine = true,
                    // 自动聚焦 + IME Search 键提交；输入停顿后另走 [SearchDebounce] 自动检索。
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    textStyle = TextStyle(
                        color = ShelfTokens.textPrimary,
                        fontSize = 16.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                    cursorBrush = SolidColor(ShelfTokens.textAccent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSearch = { onSubmit() },
                    ),
                )
                if (query.isNotBlank()) {
                    // 清空走既有搜索栈 ClearQuery 归约：复位关键词与分页态，回到空闲面板。
                    OverlayClearButton(onClear = onClearQuery)
                }
            }
            // 6dp：输入行与结果计数行之间的行内微距，面板通高已被 60% 屏高约束，块间距统一 8dp 会让首条结果被挤下去。
            Spacer(Modifier.height(6.dp))
            BasicText(
                text = if (body == ShelfSearch.OverlayBody.RESULTS) {
                    "在本地书卷与书源中匹配 ${search.visibleResults.size} 卷"
                } else {
                    SearchTokens.HINT_GUIDE
                },
                style = TextStyle(
                    color = ShelfTokens.textTertiaryReadable,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.weight(1f, fill = false)) {
                when (body) {
                    ShelfSearch.OverlayBody.HISTORY_HOT -> Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    ) {
                        SearchHistoryPanel(
                            history = search.history,
                            hot = search.hot,
                            hotSource = search.hotSource,
                            onPick = onPickHistory,
                            onRemove = onRemoveHistory,
                            onClearHistory = onClearHistory,
                        )
                    }

                    ShelfSearch.OverlayBody.LOADING -> SearchLoadingDots()

                    ShelfSearch.OverlayBody.RESULTS -> SearchResultList(
                        results = search.visibleResults,
                        query = query,
                        blocking = false,
                        paging = search.paging,
                        hasMore = search.hasMore,
                        onItemClick = onOpenItem,
                        onLoadMore = onLoadMore,
                        onRetryLoadMore = onRetryLoadMore,
                    )

                    // 检索无结果：D29 空态卡 NotFound 变体的真实宿主（推荐书单取热门词真实数据，
                    // 空表由卡内静态兜底），副文案带命中词，用户知道「搜的是什么」没命中。
                    ShelfSearch.OverlayBody.EMPTY -> Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        EmptyStateCard(
                            kind = EmptyKind.NotFound,
                            detailText = SearchTokens.EMPTY_MESSAGE,
                            recommendations = search.hot,
                        )
                    }

                    ShelfSearch.OverlayBody.ERROR -> OverlayFallbackWithCache(
                        message = (search.loadState as? SearchLoadState.Error)
                            ?.message?.ifBlank { SearchTokens.ERROR_MESSAGE }
                            ?: SearchTokens.ERROR_MESSAGE,
                        offline = false,
                        cached = search.visibleResults,
                        onRetry = onRetry,
                        onOpenItem = onOpenItem,
                    )

                    ShelfSearch.OverlayBody.OFFLINE -> OverlayFallbackWithCache(
                        message = SearchTokens.OFFLINE_MESSAGE,
                        offline = true,
                        cached = search.visibleResults,
                        onRetry = onRetry,
                        onOpenItem = onOpenItem,
                    )

                    ShelfSearch.OverlayBody.HIDDEN -> Unit
                }
            }
        }
    }
}

/**
 * 离线 / 失败兜底：文案 + 重试；有缓存结果时在下方列出。缓存列表不可翻页——
 * 分页态空闲、收口、到底与重试回调均置空，口径与旧独立搜索页一致。
 */
@Composable
private fun OverlayFallbackWithCache(
    message: String,
    offline: Boolean,
    cached: List<SearchResultItem>,
    onRetry: () -> Unit,
    onOpenItem: (SearchResultItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SearchFallbackBody(
            message = message,
            offline = offline,
            error = !offline,
            actionLabel = SearchTokens.RETRY_LABEL,
            onAction = onRetry,
        )
        if (cached.isNotEmpty()) {
            SearchResultList(
                results = cached,
                query = "",
                blocking = true,
                paging = SearchPagingState.Idle,
                hasMore = false,
                onItemClick = onOpenItem,
                onLoadMore = {},
                onRetryLoadMore = {},
            )
        }
    }
}

/** 浮层清除叉：两笔斜线自绘，墨触无 ripple。 */
@Composable
private fun OverlayClearButton(onClear: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(28.dp)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onClear() })
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(16.dp)) {
            val stroke = 1.3.dp.toPx()
            val pad = 4.dp.toPx()
            drawLine(
                color = ShelfTokens.textTertiaryReadable,
                start = androidx.compose.ui.geometry.Offset(pad, pad),
                end = androidx.compose.ui.geometry.Offset(size.width - pad, size.height - pad),
                strokeWidth = stroke,
            )
            drawLine(
                color = ShelfTokens.textTertiaryReadable,
                start = androidx.compose.ui.geometry.Offset(pad, size.height - pad),
                end = androidx.compose.ui.geometry.Offset(size.width - pad, pad),
                strokeWidth = stroke,
            )
        }
    }
}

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
