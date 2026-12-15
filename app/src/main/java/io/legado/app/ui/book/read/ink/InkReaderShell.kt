package io.legado.app.ui.book.read.ink

import android.view.View
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.frostGlass
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.BubbleCandidate
import io.legado.app.help.bubble.BubbleContent
import io.legado.app.help.candlelight.CandlelightParams
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.stats.ReadStatsRecorder

/**
 * 阅读页 Compose 壳（U5-A）。
 *
 * 结构（自底向上）：底层 [AndroidView] 挂分页引擎自绘 View；其上是手势遮罩层、
 * 气泡层；最顶层是 60dp Compose 底栏。全部 Compose 自绘，不启用 Material 默认
 * ripple / elevation / shared-axis 转场。
 *
 * 手势分区铁律：
 *  - 左 / 右 1/5：点中字 → 先出气泡；点空白 → 翻页；滑动 → 回 View fling。
 *  - 中间 3/5：点 = 查字 / 气泡；长按 = 选中；滑 = 翻页。
 *  - 底栏 60dp：Compose 全吃。
 *  - [detectTapGestures] 只吃 tap / longPress，不注册任何 drag 检测器，
 *    滑动不消费，必须回 View；真机若 View 收不到滑动，切 [DispatchMode.ViewBridge]。
 *
 * 页眉 / 页脚装配（patch235）：槽位文本由 [chromeSlots] 给出；槽位字号颜色由
 * [textStyle] 传入；页眉 / 页脚行内边距由 [headerPadding] / [footerPadding] 传入，
 * 壳层再与系统安全区 [topSafePx] / [bottomSafePx] 取 max（纯函数 [InkChromeMetrics]）；
 * 装饰线由 [dividerSpec] 裁决，缺省 spec 不出线；线的纵向位置随行高 / 字号
 * （[InkChromeMetrics.headerLineYDp] / [footerLineYDp]）估算。
 *
 * 视觉口径（换肤收口）：本壳自持的几何档位走组件库 token——顶栏磨砂带圆角
 * [ComponentTokens.sheetRadius]，描边宽 [ComponentTokens.borderWidth]；纸面 / 栏面 /
 * 金饰颜色读 D20 阅读预设色板（[palette]，随日 / 夜预设切换，属阅读域自有配色，
 * 不替换成全局皮肤色）。气泡层 / 选区 / 脚注浮层 / 底栏 / 六槽浮层等内部件皮肤
 * 归各自下游件收口，不在本壳换肤单内顺手动。
 *
 * 字号预算（W7-A / W23 接线）：[BoxWithConstraints] 视口整页高度经
 * [InkChromeBudget.fitStyleFor] 裁决——正文保底高随字号自适应放大（W20
 * [InkChromeBudget.bodyFloorDpFor]），可用高度 = 视口高 − 自适应保底高 − 底栏高；
 * 常规排版（两行总高 ≤ 可用高度）原样使用 [textStyle]，行为 0 变化；异常场景
 * （超大字号 / 超小屏）才按 1sp 步进降档到放得下（触底 9sp）。降档后的
 * 样式同时喂给页眉页脚浮层与两条装饰线的 y 估算，保证线不压字。
 *
 * 宽度预截断接线（W23）：`BoxWithConstraints` 内按行总宽扣行内左右 padding 后
 * 三等分六槽净宽 dp 表（页眉左 / 中 / 右 0/1/2、页脚左 / 中 / 右 3/4/5，顺序同
 * [InkChromeLayout] 槽序号常量），与系统字体倍率 `LocalDensity.current.fontScale`
 * 一并传入 `InkChromeOverlay`；宽度表经 [InkChromeLayout.widthTableUsable] 裁决，
 * 不可用（空表 / 非有限值 / 负值 / 尺寸不足）时回落空表，走接线前旧路径。
 *
 * @param engineView 分页引擎自绘 View，由宿主控制器创建传入。
 * @param host 壳 ↔ 宿主桥接实现。
 * @param bubbleContent 解析出的气泡内容；null 表示无气泡（含兜底 Missing 态）。
 * @param pageTick 翻页计数：变化即关闭气泡。
 * @param scrollTick 滚动计数：变化即关闭气泡。
 * @param candlelight 烛光叠层参数；恒等（关闭）时叠层不绘制，见 [CandlelightOverlay]。
 * @param dispatchMode 触摸派发模式；默认 ComposeOverlay，真机异常时切 ViewBridge。
 * @param onFallback 兜底入口回调（"web" 联网 / "notebook" 生字本）；保留位，
 *                   具体气泡内入口由 U5-B 的 InkBubble 按 allowWebSearch / allowNotebook 唤起。
 * @param textStyle 槽位文本样式（字号 / 颜色 / 单行省略）；缺省 [ChromeTextStyle] 基线。
 * @param headerPadding 页眉行配置边距 dp；壳层叠加顶部安全区后落 [InkChromeOverlay]。
 * @param footerPadding 页脚行配置边距 dp；壳层叠加底部安全区后落 [InkChromeOverlay]。
 * @param dividerSpec 装饰线规格；缺省 [ChromeDividerSpec]（不出线）。
 * @param topSafePx 顶部安全区 Dp（状态栏 / cutout）；页眉上边距与之取 max。
 * @param bottomSafePx 底部安全区 Dp（导航条）；页脚下边距与之取 max。
 * @param autoCollapse 自适应收起总开关；默认 `false`（现状行为 0 变化）。打开后按
 *        [InkChromeAutoCollapse] 三档裁决收起页眉 / 页脚；关闭时裁决恒为两行都留，
 *        不进入档位计算。
 */
@Composable
fun InkReaderShell(
    engineView: View,
    host: ReaderShellHost,
    bubbleContent: BubbleContent?,
    progress: Float,
    pageTick: Int,
    scrollTick: Int,
    onCatalog: () -> Unit,
    onTts: () -> Unit,
    onMenu: () -> Unit,
    onSeek: (Float) -> Unit,
    onBubbleAction: (Action) -> Unit,
    onCandidateSelect: (BubbleCandidate) -> Unit,
    modifier: Modifier = Modifier,
    chromeSegments: InkChromeSegments = InkChromeSegments(),
    chromeSlots: ChromeSlotTexts? = null,
    candlelight: CandlelightParams = CandlelightParams.disabled(),
    onFallback: (String) -> Unit = {},
    dispatchMode: DispatchMode = DispatchMode.ComposeOverlay,
    state: ReaderShellState = rememberReaderShellState(dispatchMode),
    textStyle: ChromeTextStyle = ChromeTextStyle(),
    headerPadding: ChromeRowPadding = ChromeRowPadding(),
    footerPadding: ChromeRowPadding = ChromeRowPadding(),
    dividerSpec: ChromeDividerSpec = ChromeDividerSpec(),
    topSafePx: Dp = 0.dp,
    bottomSafePx: Dp = 0.dp,
    autoCollapse: Boolean = false,
    // N-022 离线兜底裁决结果：由装配层从 ReadBook / 网络单源派生后传入，壳内不另存第二份状态镜像。
    offlineOutcome: InkOfflinePolicy.Outcome = InkOfflinePolicy.Outcome.None,
    // 离线失败 / 无缓存态的重试入口：交控制器走既有进章通道重载本章；缺省空操作。
    onOfflineRetry: () -> Unit = {},
    // 整页空态唯一出口：由 [InkEmptySlotArbitrator] 三路互斥裁决后传入；壳层只渲染胜出的一路，
    // 其余两路居中文案在裁决侧已被压住，本层不再各自判空叠层。
    emptySlot: InkEmptySlot = InkEmptySlot.Ready,
) {
    val density = LocalDensity.current
    val bottomBarPx = with(density) { InkTokens.BOTTOM_BAR_HEIGHT.toPx() }

    // X63：当前底色预设色板（单例控制器现读）；经 local 向下游底栏 / 提示行 / 文字面广播。
    val palette = rememberD20Palette()

    // X123：页眉页脚配置快照观察器（H12 同一观察源）。六槽绑定 / 模式 / 八边距 / 分隔线 /
    // 字号颜色全部从快照现读装配，壳层不再静态散读 ReadTipConfig / ReadBookConfig。
    val chromeSnapshot = rememberChromeConfigSnapshot()

    // X123：系统安全区直读——状态栏 / 导航条 / IME 三类 inset（挖孔 inset 由正文排版侧承接，
    // 此处不传）。调用方显式传入非 0 safe px 时作为覆盖缝；缺省 0 回落系统 inset，不硬编码
    // 状态栏 / 导航条高度。负值 / 非有限值由 metrics 纯函数夹 0 收口。
    val statusTopPx = WindowInsets.statusBars.getTop(density)
    val navBottomPx = WindowInsets.navigationBars.getBottom(density)
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val systemSafe = InkChromeMetrics.safeInsetsDp(
        topSystemPx = statusTopPx,
        topCutoutPx = 0,
        bottomSystemPx = navBottomPx,
        bottomCutoutPx = 0,
        density = density.density,
    )
    val imeBottomDp = InkChromeMetrics.dpToSafeDp(imeBottomPx, density.density)
    val resolvedTopSafeDp = if (topSafePx.value > 0f) topSafePx.value else systemSafe.first
    val resolvedBottomSafeDp = if (bottomSafePx.value > 0f) {
        bottomSafePx.value
    } else {
        maxOf(systemSafe.second, imeBottomDp)
    }

    // X123：快照 → 六槽文本注入。调用方传入 chromeSlots 时优先；否则由快照绑定 + 阅读态
    // 活值（整分钟时钟 / 电量 / 剩余时长标签）经 InkChromeValues 装配；装配异常回落旧四段口径。
    val nowMs = rememberMinuteTickMs()
    val batteryPercent = rememberBatteryPercent()
    val assembledSlots = runCatching {
        InkChromeValues.slots(
            nowMs = nowMs,
            batteryPercent = batteryPercent,
            remainLabel = chromeSegments.remainLabel,
            headerMode = chromeSnapshot.headerMode,
            footerMode = chromeSnapshot.footerMode,
            slotBindings = chromeSnapshot.toBindings(),
            statusBarVisible = chromeSnapshot.statusBarVisible,
        )
    }.getOrNull()
    val resolvedSlots: ChromeSlotTexts =
        chromeSlots ?: assembledSlots ?: ChromeSlotTexts.fromSegments(chromeSegments)

    // 条带八边距 / 槽位样式 / 分隔线规格：调用方传入非基线实例即覆盖；基线缺省回落快照装配，
    // 保证面板回写的八边距 / 字号颜色 / 分隔线开关真实落到画面，不只存配置。
    val snapHeaderPadding = ChromeRowPadding(
        leftDp = chromeSnapshot.headerPaddingLeft.toFloat(),
        topDp = chromeSnapshot.headerPaddingTop.toFloat(),
        rightDp = chromeSnapshot.headerPaddingRight.toFloat(),
        bottomDp = chromeSnapshot.headerPaddingBottom.toFloat(),
    )
    val snapFooterPadding = ChromeRowPadding(
        leftDp = chromeSnapshot.footerPaddingLeft.toFloat(),
        topDp = chromeSnapshot.footerPaddingTop.toFloat(),
        rightDp = chromeSnapshot.footerPaddingRight.toFloat(),
        bottomDp = chromeSnapshot.footerPaddingBottom.toFloat(),
    )
    val effectiveHeaderPadding =
        if (headerPadding == ChromeRowPadding()) snapHeaderPadding else headerPadding
    val effectiveFooterPadding =
        if (footerPadding == ChromeRowPadding()) snapFooterPadding else footerPadding
    val snapTextStyle = InkChromeStyles.from(chromeSnapshot.textSize, chromeSnapshot.textColor)
    val effectiveTextStyle =
        if (textStyle == ChromeTextStyle()) snapTextStyle else textStyle
    val snapDividerSpec = InkChromeDividers.spec(
        showHeaderLine = chromeSnapshot.showHeaderLine,
        showFooterLine = chromeSnapshot.showFooterLine,
        tipDividerColor = chromeSnapshot.dividerColor,
        headerVisible = resolvedSlots.headerVisible,
        footerVisible = resolvedSlots.footerVisible,
    )
    val effectiveDividerSpec =
        if (dividerSpec == ChromeDividerSpec()) snapDividerSpec else dividerSpec

    // 底栏占位（H22，W7-C 实证 + W7-D 纯函数）：底栏是本壳最后一个子节点、Z 序最高，
    // 展开态 60dp 不透明纸面（InkBottomBar 的 height(BOTTOM_BAR_HEIGHT) + bgSurface），
    // 页脚行只按 6dp 内缩就会整条落在底栏条带内被盖住。占位与底部安全区是两段独立
    // 占位（导航条在底栏之下），必须相加而不是取 max。
    val barReserveDp = InkChromeMetrics.chromeBottomReserveDp(
        barVisible = state.barVisible,
        barHeightDp = InkTokens.BOTTOM_BAR_HEIGHT.value,
    )

    // 页眉 / 页脚实际行内边距：配置八值 + 系统安全区取 max（metrics 纯函数，负数夹 0）；
    // 页脚下边距再叠加底栏占位，使六槽与装饰线整体抬到底栏之上。
    val headerRow = InkChromeMetrics.headerPadding(
        leftDp = effectiveHeaderPadding.leftDp.toInt(),
        rightDp = effectiveHeaderPadding.rightDp.toInt(),
        topDp = effectiveHeaderPadding.topDp.toInt(),
        bottomDp = effectiveHeaderPadding.bottomDp.toInt(),
        topSafeDp = resolvedTopSafeDp,
    )
    val footerRow = InkChromeMetrics.footerPadding(
        leftDp = effectiveFooterPadding.leftDp.toInt(),
        rightDp = effectiveFooterPadding.rightDp.toInt(),
        topDp = effectiveFooterPadding.topDp.toInt(),
        bottomDp = effectiveFooterPadding.bottomDp.toInt(),
        bottomSafeDp = resolvedBottomSafeDp,
    ).let { base ->
        base.copy(
            bottomDp = InkChromeMetrics.footerBottomWithBarDp(
                configuredBottomDp = effectiveFooterPadding.bottomDp.toInt(),
                safeBottomDp = resolvedBottomSafeDp,
                reserveDp = barReserveDp,
            ).toFloat(),
        )
    }

    // 壳侧包装：命中先记录锚点（气泡定位用），再交宿主解析 / 关闭。
    val shellHost = remember(host, state) {
        object : ReaderShellHost by host {
            override fun requestBubble(hit: CharHit) {
                state.showBubble(hit)
                host.requestBubble(hit)
            }

            override fun onCenterTap(x: Float, y: Float, hit: CharHit?) {
                if (hit != null) state.showBubble(hit) else state.dismissBubble()
                host.onCenterTap(x, y, hit)
            }

            override fun dismissBubble() {
                state.dismissBubble()
                host.dismissBubble()
            }
        }
    }

    // 翻页 / 滚动立刻关闭气泡（0ms）
    LaunchedEffect(pageTick, scrollTick) {
        state.dismissBubble()
    }

    // 语速桥（core ReadingPaceEstimator 接线）：切章清空旧节奏样本；每次翻页 / 滚动把本页字数
    // 与剩余字数喂给桥，脚注行出本段字/分与剩余时长区间。进度真值仍读 ReadBook，桥不存镜像。
    val paceChapterUrl = ReadBook.curTextChapter?.chapter?.url.orEmpty()
    LaunchedEffect(paceChapterUrl) { InkPaceBridge.reset() }
    LaunchedEffect(pageTick, scrollTick) {
        val chapter = ReadBook.curTextChapter
        val pageChars = shellHost.currentTextPage()?.text?.length ?: 0
        val remaining = chapter?.getUnRead(ReadBook.durPageIndex)?.length ?: 0
        InkPaceBridge.recordTurn(pageChars, InkPaceBridge.isNightNow())
        InkPaceBridge.refresh(remaining)
    }

    // 阅读留痕桥（事件流落库）：切章收口上一段并按当前书开新段；每次翻页 / 滚动记本页字数与
    // 页数；壳离开组合时收口当前段。真值读 ReadBook，采集器不存进度镜像；空段不落盘凑数。
    val statsChapterUrl = ReadBook.curTextChapter?.chapter?.url.orEmpty()
    DisposableEffect(statsChapterUrl) {
        val statsBook = ReadBook.book
        ReadStatsRecorder.enterChapter(
            bookUrl = statsBook?.bookUrl.orEmpty(),
            bookName = statsBook?.name.orEmpty(),
            author = statsBook?.author.orEmpty(),
            chapterIndex = ReadBook.durChapterIndex,
        )
        onDispose { ReadStatsRecorder.flush("leave") }
    }
    LaunchedEffect(pageTick, scrollTick) {
        val statsPageChars = shellHost.currentTextPage()?.text?.length ?: 0
        ReadStatsRecorder.recordTurn(ReadBook.durChapterIndex, statsPageChars)
    }

    // 翻页短播报（无障碍）：pageTick / scrollTick 变化取当前就绪态页序，经 LiveRegion Polite
    // 短念「第 N 页，共 M 页」；只报页序、不重复章名（口径见 InkA11y）。
    // 去抖（验收 P1）：窗口 [InkAnnouncePolicy.DEBOUNCE_MS] 内连翻只留最后一次；本 effect 在
    // 下次 tick 时被取消、delay 重启计时，静默满窗后落地末页——只防抖、不丢停住的那一页。
    // 复位（验收 P2）：离开就绪态（非 Ready）时待播与已播一并清空，隐藏节点不残留旧页序。
    // 决策 / 复位规则收口纯 JVM 状态机 [InkAnnounceDebouncer]，壳层不存第二份页序镜像。
    val announceLabel = remember { mutableStateOf<String?>(null) }
    val announceDebouncer = remember { InkAnnounceDebouncer() }
    LaunchedEffect(pageTick, scrollTick) {
        val decision = announceDebouncer.onTick(shellHost.textPageState()) { ready ->
            InkA11y.announcePage(ready.pageIndex, ready.pageCount)
        }
        when (decision) {
            InkAnnounceDebouncer.Decision.Reset -> announceLabel.value = null
            InkAnnounceDebouncer.Decision.IgnoredInitial -> Unit
            InkAnnounceDebouncer.Decision.Pending -> {
                delay(InkAnnouncePolicy.DEBOUNCE_MS)
                announceLabel.value = announceDebouncer.settle(System.currentTimeMillis())
            }
        }
    }

    // 宿主气泡内容被外部关闭（返回键 / 翻页 / 进度跳转 / 章切换）时，同步清掉壳侧镜像状态，
    // 避免 state 残留 Visible 锚点；内容非空时不动，展示状态仍由宿主灌入。
    LaunchedEffect(bubbleContent) {
        if (bubbleContent == null) state.dismissBubble()
    }

    // ViewBridge 降级通道：挂 / 摘引擎 View 监听
    val bridge = remember { ViewGestureBridge(shellHost, bottomBarPx) }
    LaunchedEffect(engineView, dispatchMode) {
        if (dispatchMode == DispatchMode.ViewBridge) {
            bridge.attach(engineView)
        } else {
            bridge.detach(engineView)
        }
    }

    // X63：预设切换即时下发给竖排自绘 View；只换色板不重建引擎（几何与颜色无关）。
    LaunchedEffect(engineView, D20PresetController.current) {
        (engineView as? VerticalPageView)?.applyD20Preset(D20PresetController.current)
    }

    CompositionLocalProvider(LocalD20Palette provides palette) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.paper),
    ) {
        val viewW = maxWidth.value
        val viewH = maxHeight.value

        // W23：六槽净宽 dp 表。页眉三槽扣页眉左右 padding、页脚三槽扣页脚左右 padding；
        // 顺序与 InkChromeLayout 槽序号常量一致（页眉 0/1/2，页脚 3/4/5）。槽间空隙
        // 口径 = 0dp：Row 现有 weight 等分，无显式 Spacer / spacedBy（见 Layout 纯函数）。
        // 宽度表不可用时回落空表，预截断整条路径不触发，行为与接线前 0 变化。
        val fontScale = density.fontScale
        // 六槽净宽表只取决于视口宽与两行左右 padding；表本身不随 fontScale / 样式变化。
        // 提 remember 缓存：输入不变时不重建两张三槽表与拼接六槽表（稳态 0 List、0 Float 装箱）。
        val slotWidthsDp = remember(maxWidth, headerRow, footerRow) {
            val headerSlotWidths = InkChromeLayout.rowSlotWidthsDp(
                rowWidthDp = maxWidth.value,
                leftPaddingDp = headerRow.leftDp,
                rightPaddingDp = headerRow.rightDp,
            )
            val footerSlotWidths = InkChromeLayout.rowSlotWidthsDp(
                rowWidthDp = maxWidth.value,
                leftPaddingDp = footerRow.leftDp,
                rightPaddingDp = footerRow.rightDp,
            )
            headerSlotWidths + footerSlotWidths
        }
        val effectiveSlotWidths = if (InkChromeLayout.widthTableUsable(slotWidthsDp)) {
            slotWidthsDp
        } else {
            emptyList()
        }

        // 字号预算裁决：可用高度 = 视口高 − 自适应保底高；两行总高超预算才降档，
        // 常规排版原样返回 textStyle 实例，行为 0 变化。降档后样式同时供浮层与装饰线 y
        // 使用，同字号保证线不压字。
        // 底栏高度不再单列：底栏占位已叠加进 footerRow.bottomDp（H22），两行总高估算里
        // 已含这 60dp，若这里再传 bottomBarDp 会重复扣减，故固定传 0f。
        // remember 键覆盖全部入参：视口高、样式、两行 padding、底栏可见态、宽度表、字体倍率。
        val fittedStyle = remember(
            maxHeight,
            effectiveTextStyle,
            headerRow,
            footerRow,
            state.barVisible,
            effectiveSlotWidths,
            fontScale,
        ) {
            InkChromeBudget.fitStyleFor(
                fontSizeSp = effectiveTextStyle.fontSizeSp,
                preferred = effectiveTextStyle,
                viewHeightDp = maxHeight.value,
                bottomBarDp = 0f,
                headerTopDp = headerRow.topDp,
                headerBottomDp = headerRow.bottomDp,
                footerTopDp = footerRow.topDp,
                footerBottomDp = footerRow.bottomDp,
            )
        }

        // W79：autoCollapse 总开关（默认关，行为 0 变化）。打开后按 [InkChromeAutoCollapse]
        // 三档裁决收起页眉 / 页脚；关闭时裁决恒为两行都留，与接线前逐字节等价。
        // 行高口径：正文 20sp × fontScale × LINE_HEIGHT_FACTOR（同 AutoCollapse 测试口径）；
        // 行带实占 = 上下边距 + 字号行高（fontScale 折算）。
        val collapsePlan = InkChromeAutoCollapse.autoCollapsePlan(
            viewHeightDp = maxHeight.value,
            headerRowsDp = headerRow.topDp + headerRow.bottomDp +
                fittedStyle.fontSizeSp * fontScale * InkChromeMetrics.LINE_HEIGHT_FACTOR,
            footerRowsDp = footerRow.topDp + footerRow.bottomDp +
                fittedStyle.fontSizeSp * fontScale * InkChromeMetrics.LINE_HEIGHT_FACTOR,
            bodyMinLines = InkChromeAutoCollapse.DEFAULT_BODY_MIN_LINES,
            lineHeightDp = 20f * fontScale * InkChromeMetrics.LINE_HEIGHT_FACTOR,
            autoCollapse = autoCollapse,
        )

        // X56 顶栏磨砂带高度：页眉行内边距 + 降档后字号行高（口径同 collapsePlan 头行预算）。
        val headerBandHeightDp = headerRow.topDp + headerRow.bottomDp +
            fittedStyle.fontSizeSp * fontScale * InkChromeMetrics.LINE_HEIGHT_FACTOR
        val headerBandShape = RoundedCornerShape(
            topStart = ComponentTokens.sheetRadius,
            topEnd = ComponentTokens.sheetRadius,
        )

        // 装饰线纵向位置：按行内边距 + 降档后字号行高估算，线不压字、不整屏覆盖（纯函数）。
        val headerLineYDp = InkChromeMetrics.headerLineYDp(
            topDp = headerRow.topDp.toInt(),
            fontSizeSp = fittedStyle.fontSizeSp,
            bottomDp = headerRow.bottomDp.toInt(),
        )
        val footerLineYDp = InkChromeMetrics.footerLineYDp(
            fontSizeSp = fittedStyle.fontSizeSp,
            bottomDp = footerRow.bottomDp.toInt(),
        )

        // 1) 分页引擎自绘 View（底层，不动）
        AndroidView(
            factory = { engineView },
            modifier = Modifier.fillMaxSize(),
        )

        // 1b) 引擎文字面：ContentTextView AndroidView，吃控制器出页缝 currentTextPage()；
        // 透明背景只画字，空态文案由本层兜底（R6 图层顺序，B4-07）。
        // 通用空态块只在裁决胜出方为 Generic 时放开：横排正文空 / 离线无缓存两路胜出时，
        // 本层通用文案由互斥闸压住，避免两层居中叠字。
        InkTextPageSurface(
            host = shellHost,
            pageTick = pageTick,
            genericEmptyVisible = emptySlot is InkEmptySlot.Generic,
        )

        // 无障碍翻页播报节点：LiveRegion Polite 承载短播报；纯语义节点，不画视觉内容、不抢手势。
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .size(1.dp)
                .semantics {
                    announceLabel.value?.let { contentDescription = it }
                    liveRegion = LiveRegionMode.Polite
                },
        )

        // N-003 横排正文空态：仅裁决胜出方为 HorizontalBody 时叠居中两行文案；竖排 / 就绪 /
        // 离线无缓存 / 通用边界均由互斥闸归到别的出口，本层不双写。文案唯一出处 HorizontalEmptyStates。
        (emptySlot as? InkEmptySlot.HorizontalBody)?.let { bodySlot ->
            Column(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    text = bodySlot.hint.title,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                        color = palette.ink,
                    ),
                )
                BasicText(
                    text = bodySlot.hint.detail,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.5.sp,
                        color = palette.muted,
                    ),
                )
            }
        }

        // 1c) 页眉页脚六槽对位浮层（patch233：六槽 + 占位符真替换；patch235：样式 / 边距接线）；
        // 空白段不落字，不遮翻页手势区。未给六槽快照时回落旧四段口径（patch210 视觉不回退）。
        // 六槽快照：collapsePlan 只收不放——档位隐藏行时与既有模式门禁 headerVisible /
        // footerVisible 合取；开关关闭时 plan 两行都留，结果与接线前一致。
        val shellSlots = run {
            val base = resolvedSlots
            base.copy(
                headerVisible = collapsePlan.headerVisible && base.headerVisible,
                footerVisible = collapsePlan.footerVisible && base.footerVisible,
            )
        }

        // X56 顶栏磨砂：页眉行背后叠真实层磨砂（frostGlass 统一 12dp 档）+ 暖金 1dp 描边；
        // 槽位文字绘在磨砂层之上，收起 / 隐藏行时不叠磨砂带。
        if (state.barVisible && shellSlots.headerVisible) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .height(headerBandHeightDp.dp)
                    .frostGlass(shape = headerBandShape)
                    // X63：磨砂保底 tint 用预设同色系表面色覆盖，深色预设下顶栏不留浅色割裂块。
                    .background(palette.surface.copy(alpha = 0.72f), headerBandShape)
                    .border(ComponentTokens.borderWidth, palette.gold, headerBandShape),
            )
        }
        InkChromeOverlay(
            slots = shellSlots,
            modifier = Modifier.fillMaxSize(),
            textStyle = fittedStyle,
            headerPadding = headerRow,
            footerPadding = footerRow,
            slotWidthsDp = effectiveSlotWidths,
            fontScale = fontScale,
        )

        // 1c-2) 装饰线：页眉 / 页脚分隔线可见性由配置 + 槽位行可见性裁决（见 InkChromeDividers.spec）；
        // 缺省 spec 不出线。叠在浮层之上、手势层之下，不消费手势。线 y 随行高 / 字号跟随。
        InkChromeDivider(
            spec = effectiveDividerSpec,
            modifier = Modifier.fillMaxSize(),
            headerLineYDp = headerLineYDp,
            footerLineYDp = footerLineYDp,
        )

        // X4 头尾提示条（旧壳头 / 尾 ReaderInfoView 的 Compose 等价物）：六槽浮层该行三槽全空时，
        // 由提示条兜底渲染 ReadTipConfig 模板槽位（书名 / 章节 / 时间 / 电量 / 页码 / 进度），
        // 字号现读提示字号配置；浮层该行有字时提示条不叠第二行，避免两套信息行并排叠加。
        // 随底栏同一显隐态开合，不另立一套页眉 / 页脚编排。
        if (state.barVisible && !shellSlots.headerHasText) {
            InkHeaderTipBar(progress = progress, modifier = Modifier.align(Alignment.TopCenter))
        }
        if (state.barVisible && !shellSlots.footerHasText) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                InkFooterTipBar(progress = progress)
                // 语速 / 剩余时长脚注行：样本不足时桥内零高度，不占槽位。
                InkPaceLabel()
            }
        }

        // 1d) 烛光叠层：左上暖光 + 右下暗角 + 可选颗粒；不消费手势，恒等参数下零绘制。
        CandlelightOverlay(
            params = candlelight,
            modifier = Modifier.fillMaxSize(),
        )

        // 2) 手势遮罩层（仅 ComposeOverlay 模式吃点 / 长按；滑动不消费）
        if (dispatchMode == DispatchMode.ComposeOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(shellHost, bottomBarPx) {
                        detectTapGestures(
                            onTap = { offset ->
                                (engineView as? VerticalPageView)?.notifyInteraction()
                                // 经桥接侧分区 + 路由；桥内并行喂 core 手势桥，可见结论不变。
                                bridge.tap(offset.x, offset.y, viewW, viewH)
                            },
                            onLongPress = { offset ->
                                (engineView as? VerticalPageView)?.notifyInteraction()
                                bridge.longPress(offset.x, offset.y, viewW, viewH)
                                // X4：长按正文区域抬起「更多」轻菜单；翻页动画中 / 已有文字选区时
                                // 不抢手势，门禁口径同 [GestureRouter.onLongPress]。
                                if (!shellHost.isPageAnimating() && !shellHost.isTextSelected()) {
                                    InkReaderMenuBridge.openMoreMenu()
                                }
                            },
                        )
                    },
            )
        }

        // 3) 气泡层：定位 / 尖角 / 候选循环由 U5-B 的 InkBubble 按锚点自绘。
        val bubbleState = state.bubbleState
        if (bubbleState is BubbleState.Visible && bubbleContent != null) {
            InkBubble(
                content = bubbleContent,
                anchor = bubbleState.anchor,
                onAction = onBubbleAction,
                onCandidateSelected = onCandidateSelect,
                onDismiss = { shellHost.dismissBubble() },
                onFallback = onFallback,
            )
        }

        // N-022 离线横幅位：文案取策略 bannerOf（None / NoCache 返回 null，不建横幅节点）；
        // 位置在六槽浮层之上、手势层之上，避免横幅被正文手势吃掉。取色沿用本壳 D20 色板，
        // 磨砂 + 暖金描边口径与顶栏磨砂带一致，不另立色值。
        InkOfflinePolicy.bannerOf(offlineOutcome)?.let { bannerText ->
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .frostGlass(shape = RoundedCornerShape(ComponentTokens.sheetRadius))
                    .background(palette.surface.copy(alpha = 0.82f), RoundedCornerShape(ComponentTokens.sheetRadius))
                    .border(ComponentTokens.borderWidth, palette.gold, RoundedCornerShape(ComponentTokens.sheetRadius))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = bannerText,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 13.sp,
                        color = palette.ink,
                    ),
                )
                // 重试入口按 retryVisible 裁决：在线失败 / 离线无缓存给；读缓存态不给，点了也没用。
                if (InkOfflinePolicy.retryVisible(offlineOutcome)) {
                    InkButton(
                        text = "重试",
                        onClick = onOfflineRetry,
                        variant = InkButtonVariant.SECONDARY,
                    )
                }
            }
        }

        // N-022 NoCache 整页空态：仅裁决胜出方为 OfflineNoCache（离线无缓存）时铺居中两行 + 重试；
        // 横排正文空 / 通用边界在互斥闸下归各自出口，本块不与正文 / 横幅同屏叠字抢注意力。
        (emptySlot as? InkEmptySlot.OfflineNoCache)?.let { offlineSlot ->
            val offlineHint = offlineSlot.hint
            Column(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    text = offlineHint.title,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                        color = palette.ink,
                    ),
                )
                BasicText(
                    text = offlineHint.detail,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.5.sp,
                        color = palette.muted,
                    ),
                )
                if (InkOfflinePolicy.retryVisible(offlineOutcome)) {
                    InkButton(
                        text = "重试",
                        onClick = onOfflineRetry,
                        variant = InkButtonVariant.PRIMARY,
                    )
                }
            }
        }

        // 4) 底栏（最顶层，Compose 全吃）
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            InkBottomBar(
                visible = state.barVisible,
                progress = progress,
                onCatalog = onCatalog,
                onTts = onTts,
                onMenu = onMenu,
                onSeek = onSeek,
            )
        }
    }
    }
}
