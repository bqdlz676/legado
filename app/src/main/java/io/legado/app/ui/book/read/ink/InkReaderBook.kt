package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.BubbleCandidate
import io.legado.app.help.chrono.ContextAnchor

/**
 * 阅读页闭环入口（U5-A 对外 Compose 面）。
 *
 * 把 [InkReadController]（分页引擎 / 气泡引擎 / 时空锚接线宿主）与 [InkReaderShell]
 * （手势遮罩 + 气泡层 + 底栏壳）组装到一起：
 *
 * 打开书 → [InkReadController.syncChapterFromReadBook] 从 `model/ReadBook` 回源当前书 / 章、
 * 锚定时空总线与候选年代区间、竖排分页 → 竖排逐字绘制 → 短按字 hitTest 命中 →
 * BubbleResolver.resolve 出气泡；边缘空白翻页走 ReadBook 页 / 章通道；长按不出气泡。
 *
 * 状态源（R5，B4-06）：本件不再把书 / 章标题 / 正文文本流传进控制器；章 / 页 / 进度真值
 * 唯一在 `model/ReadBook`，控制器从 ReadBook 现读、变更写回。宿主 Activity 把
 * 目录 / 朗读 / 更多 / 进度跳转 / 气泡动作 / 候选切换回调接进来；引擎细节不在此层外露。
 *
 * 配置接线（H12，patch243）：八处页眉页脚边距、字号、颜色、分隔线开关 / 颜色、页眉页脚
 * 两模式、六槽类型 / 模板一律经 rememberChromeConfigSnapshot 收口为不可变
 * ChromeConfigSnapshot，本件不再散读 ReadBookConfig / ReadTipConfig 静态属性。
 * 快照由观察器持有 State：配置改动 → 快照失效重组 → 下游从快照取值，不再靠 remember 键
 * 碰运气触发重算。装配口径与旧实现逐项一致：
 *  - 八处边距 → [InkChromeMetrics] 出 [ChromeRowPadding]（安全区由壳层叠加）；
 *  - 字号 / 颜色 → [InkChromeStyles.from] 出 [ChromeTextStyle]；
 *  - 分隔线开关 + 槽位行可见性 → [InkChromeDividers.spec] 出 [ChromeDividerSpec]；
 *  - 剩余时长 `{剩余时长}` 经 `chromeSegments.remainLabel` 喂进六槽快照。
 *
 * 安全区（patch243 · W4-B）：本件经 `LocalView.current` 的 RootWindowInsets 同时读
 * `systemBars`（状态栏 / 导航条）与 `displayCutout`（挖孔 / 刘海），顶 / 底轴向分别
 * 取两路 max（纯函数 [InkChromeMetrics.safeInsetsDp]），px 除以 density 转 dp，灌入
 * Shell 的 `topSafePx` / `bottomSafePx`；取不到落 0，不抛、不挂广播、不改 Activity /
 * 控制器。横屏挖孔的左 / 右 inset 不在本件口径内（由正文排版负责）。
 *
 * 不变式（归位口径，B4-05 / B4-06）：
 *  - 本件只做装配，不复制控制器的引擎编排 / 缓存 / 裁决逻辑；控制器经 [controller] 槽位
 *    注入，缺省由 [rememberInkReadController] 随 Composition 记住单例，宿主可自定义接管；
 *  - 动作 / 候选回调缺省实现保留：[onBubbleAction] 缺省走 [InkActionDispatcher.dispatch]
 *    单一出口，[onCandidateSelect] 缺省走控制器整词解析重查；
 *  - 空正文 / 空章节由引擎与渲染层兜底，本层不造第二份章文本 / 进度 / 样式状态（R5）；
 *  - Context 只在本 Composable 作用域经 `LocalContext` 读取交分发器，不向控制器外的
 *    全局对象回传 Activity。
 *
 * @param onBubbleAction 气泡动作回调；缺省走 [InkActionDispatcher] 分发到地图 / 人物 /
 *                       纪年 / 关系页。宿主需要自定义接管时传入自己的实现。
 * @param onCandidateSelect 候选切换：候选条目回传宿主，由控制器走整词解析重查回填。
 * @param onFallback 兜底入口回调（"web" 联网 / "notebook" 生字本）；缺省为空操作。
 */
@Composable
fun InkReaderBook(
    onCatalog: () -> Unit,
    onTts: () -> Unit,
    onMenu: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    controller: InkReadController = rememberInkReadController(),
    onBubbleAction: ((Action) -> Unit)? = null,
    onCandidateSelect: ((BubbleCandidate) -> Unit)? = null,
    onFallback: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current

    // 缺省动作分发：五子类 Action 接对应页 / 卡片；未接通的动作 chip 置灰（见 InkActionDispatcher）。
    // 路由裁决（W78 纯裁决 InkReaderBookDecide）：宿主传入回调优先；未传入回落共享时空锚点
    // 的分发器单一出口。冻结签名：dispatch(action, context, anchor)，锚点取共享时空总线。
    val actionRoute = InkReaderBookDecide.routeAction(onBubbleAction != null)
    val actionHandler: (Action) -> Unit = when (actionRoute) {
        InkReaderBookDecide.ActionRoute.HostHandler -> onBubbleAction ?: { _ -> }
        InkReaderBookDecide.ActionRoute.DefaultDispatcher -> { action ->
            InkActionDispatcher.dispatch(action, context, ContextAnchor)
        }
    }

    // 缺省候选切换：走控制器整词解析重查回填；宿主需要自定义接管时传入自己的实现。
    val candidateRoute = InkReaderBookDecide.routeCandidate(onCandidateSelect != null)
    val candidateHandler: (BubbleCandidate) -> Unit = when (candidateRoute) {
        InkReaderBookDecide.CandidateRoute.HostHandler -> onCandidateSelect ?: { _ -> }
        InkReaderBookDecide.CandidateRoute.ControllerSwitch -> controller::switchCandidate
    }

    // 控制器随 Composition 挂载后从 ReadBook 回源当前章 / 页；
    // 后续章 / 页变化由 ReadBook 回调触发控制器再同步，本效应不另存章文本镜像。
    LaunchedEffect(controller) {
        controller.syncChapterFromReadBook()
    }

    // 六槽快照（patch233）：配置六槽 × 占位符真值。真值一律现读 —— 页 / 章 / 进度走
    // ReadBook（控制器翻页后 chromeSegments 变化触发重算），时间 / 电量走两个最小 Composable。
    // 未挂六槽配置时 assemble 落全空，壳层回落旧四段口径，不产生空行。
    val batteryPercent = rememberBatteryPercent()
    val nowMs = rememberMinuteTickMs()
    val chromeSegments = controller.chromeSegments

    // H12 配置快照：字号 / 颜色 / 分隔线色 / 两模式 / 八边距 / 两开关 / 六槽类型与模板 /
    // 状态栏可见性一次性收口；观察器持有 State，配置改动后快照替换、驱动本层重组取值。
    val chromeConfig = rememberChromeConfigSnapshot()

    // 系统栏 + 挖孔安全区（patch243 · W4-B）：RootWindowInsets 的 systemBars 与
    // displayCutout 顶 / 底分别取 max；取不到 inset（rootInsets == null）落 0，
    // 全程可空链式 + 默认值兜底，不捕获异常、不做非空断言。普通屏无挖孔时 cutout 各路为 0，
    // 行为与只取 systemBars 完全一致。横屏 cutout 左右 inset 本件不消费。
    val view = LocalView.current
    val density = LocalDensity.current
    val rootInsets = ViewCompat.getRootWindowInsets(view)
    val systemBars = rootInsets?.getInsets(WindowInsetsCompat.Type.systemBars())
    val cutout = rootInsets?.getInsets(WindowInsetsCompat.Type.displayCutout())
    // 安全区可空链裁决（W78 纯裁决 InkReaderBookDecide）：null inset 各路落 0，
    // 顶 / 底分别取 max，px 经 density 转 dp；取不到 inset 落 0，不抛、不挂广播。
    val safeInsets = InkReaderBookDecide.resolveSafeInsets(
        systemBars = InkReaderBookDecide.NullableInsets(
            top = systemBars?.top,
            bottom = systemBars?.bottom,
        ),
        cutout = InkReaderBookDecide.NullableInsets(
            top = cutout?.top,
            bottom = cutout?.bottom,
        ),
        density = density.density,
    )
    val topSafeDp = safeInsets.topDp
    val bottomSafeDp = safeInsets.bottomDp

    // 页眉边距：配置四值（dp）→ 行内 padding；安全区由壳层 topSafePx 叠加，本层给 0f。
    val headerPadding = remember(chromeConfig) {
        InkChromeMetrics.headerPadding(
            leftDp = chromeConfig.headerPaddingLeft,
            rightDp = chromeConfig.headerPaddingRight,
            topDp = chromeConfig.headerPaddingTop,
            bottomDp = chromeConfig.headerPaddingBottom,
            topSafeDp = 0f,
        )
    }

    // 页脚边距：配置四值（dp）→ 行内 padding；安全区由壳层 bottomSafePx 叠加，本层给 0f。
    val footerPadding = remember(chromeConfig) {
        InkChromeMetrics.footerPadding(
            leftDp = chromeConfig.footerPaddingLeft,
            rightDp = chromeConfig.footerPaddingRight,
            topDp = chromeConfig.footerPaddingTop,
            bottomDp = chromeConfig.footerPaddingBottom,
            bottomSafeDp = 0f,
        )
    }

    // 槽位文本样式：字号（5..50 由配置侧夹取）+ 颜色（0 = 默认色）。
    val textStyle = remember(chromeConfig) {
        InkChromeStyles.from(chromeConfig.textSize, chromeConfig.textColor)
    }

    // 六槽上屏快照：配置 + 阅读态 + 时钟 + 电量 + 剩余时长一次装配。
    // 快照键覆盖全部配置项；模式、六槽绑定与状态栏可见性也由快照注入，装配层不再回头静态读配置（H12）。
    val chromeSlots = remember(chromeConfig, chromeSegments, batteryPercent, nowMs) {
        InkChromeValues.slots(
            nowMs,
            batteryPercent,
            remainLabel = chromeSegments.remainLabel,
            headerMode = chromeConfig.headerMode,
            footerMode = chromeConfig.footerMode,
            slotBindings = chromeConfig.toBindings(),
            statusBarVisible = chromeConfig.statusBarVisible,
        )
    }

    // 装饰线规格：开 / 关随配置，实际出线再与槽位行可见性合取（见 InkChromeDividers.spec）。
    val dividerSpec = InkChromeDividers.spec(
        showHeaderLine = chromeConfig.showHeaderLine,
        showFooterLine = chromeConfig.showFooterLine,
        tipDividerColor = chromeConfig.dividerColor,
        headerVisible = chromeSlots.headerVisible,
        footerVisible = chromeSlots.footerVisible,
    )

    InkReaderShell(
        engineView = controller.pageView,
        host = controller,
        bubbleContent = controller.bubbleContent,
        progress = controller.progress,
        pageTick = controller.pageTick,
        scrollTick = controller.scrollTick,
        onCatalog = onCatalog,
        onTts = onTts,
        onMenu = onMenu,
        onSeek = onSeek,
        onBubbleAction = actionHandler,
        onCandidateSelect = candidateHandler,
        onFallback = when (InkReaderBookDecide.routeFallback(onFallback != null)) {
            InkReaderBookDecide.FallbackRoute.HostHandler -> onFallback ?: { _ -> }
            InkReaderBookDecide.FallbackRoute.Noop -> { _ -> }
        },
        modifier = modifier,
        chromeSegments = chromeSegments,
        chromeSlots = chromeSlots,
        candlelight = controller.themeState.theme.toCandlelightParams(),
        textStyle = textStyle,
        headerPadding = headerPadding,
        footerPadding = footerPadding,
        dividerSpec = dividerSpec,
        topSafePx = topSafeDp.dp,
        bottomSafePx = bottomSafeDp.dp,
    )
}
