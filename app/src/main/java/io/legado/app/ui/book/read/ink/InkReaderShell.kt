package io.legado.app.ui.book.read.ink

import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.BubbleCandidate
import io.legado.app.help.bubble.BubbleContent
import io.legado.app.help.candlelight.CandlelightParams
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadBook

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
 * 一并传入 `InkChromeOverlay`；宽度表一律经 [InkChromeLayout.clampedSlotWidths] 顶到
 * 24dp 单槽下限，**任何屏幕尺寸下预截断都生效**——不再有"表不达标就关掉截断"的降级分支。
 *
 * @param engineView 分页引擎自绘 View，由宿主控制器创建传入。
 * @param chromeSlots 六槽文本，**必填**：装配一律走 [InkChromeSix.assemble]。不允许再退回
 *   `ChromeSlotTexts.fromSegments`（那条路把 headerRight 恒置空，等于静默丢一槽能力）。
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
 * @param footnote 脚注路由（A7）；非空时正文点上标优先开脚注面板（不出气泡），并在壳内
 *                 底贴浮层渲染脚注原文 + 「返回正文」。null = 本舱未启用脚注链路。
 * @param linkRoute 链接路由（B1–B4）；非空时点中正文链接列先走链接裁决（内部章 / 锚点 / 外链 /
 *                 转交脚注），未命中才落气泡。null = 本舱未启用链接链路。
 * @param gallery 图集路由（C1/C2）；非空时点正文图先开图集（不出气泡），浮层位图槽走既有 Glide 通道，
 *                返回键与「关闭」都走 `dismiss()` 回原位。null = 本舱不挂图集。
 * @param aloudRoute 朗读路由（D1–D3）；非空时底栏「朗读」走三态切换（起 / 暂停 / 续播），
 *                 气泡与脚注浮层在场互斥暂停、翻页跟随不打断。null = 沿用宿主直连回调。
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
    chromeSlots: ChromeSlotTexts,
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
    // 页眉页脚线注入的真实页脚行高：给定后菜单整体上移让位，默认 0 等价旧行为。（来自 patch2xx-选中段来源）
    chromeFooterInset: Dp = 0.dp,
    // 脚注标记命中判定（可选注入，来自 patch2xx-选中段来源的接缝 S4）：与 footnote 路由二者取"或"。
    footnoteHitAt: ((Int) -> Boolean)? = null,
    footnote: InkFootnoteRoute? = null,
    linkRoute: InkLinkOpenRoute? = null,
    aloudRoute: InkAloudRoute? = null,
    gallery: InkImageHitRoute? = null,
) {
    val density = LocalDensity.current
    val bottomBarPx = with(density) { InkTokens.BOTTOM_BAR_HEIGHT.toPx() }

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
        leftDp = headerPadding.leftDp.toInt(),
        rightDp = headerPadding.rightDp.toInt(),
        topDp = headerPadding.topDp.toInt(),
        bottomDp = headerPadding.bottomDp.toInt(),
        topSafeDp = topSafePx.value,
    )
    val footerRow = InkChromeMetrics.footerPadding(
        leftDp = footerPadding.leftDp.toInt(),
        rightDp = footerPadding.rightDp.toInt(),
        topDp = footerPadding.topDp.toInt(),
        bottomDp = footerPadding.bottomDp.toInt(),
        bottomSafeDp = bottomSafePx.value,
    ).let { base ->
        base.copy(
            bottomDp = InkChromeMetrics.footerBottomWithBarDp(
                configuredBottomDp = footerPadding.bottomDp.toInt(),
                safeBottomDp = bottomSafePx.value,
                reserveDp = barReserveDp,
            ).toFloat(),
        )
    }

    // N05 选区来源（来自 patch2xx-选中段来源）：字位表 / 正文 / 标题长度全部现取，不存第二份真值。
    val selectionHost = remember(engineView) {
        InkSelectionHost(
            pageProvider = { (engineView as? VerticalPageView)?.page },
            appContext = engineView.context.applicationContext,
        )
    }

    // 壳侧包装：命中先记录锚点（气泡定位用），再交宿主解析 / 关闭。
    // 脚注上标（A7）在气泡之前裁决：点中上标直接开脚注面板，不出气泡、不进 Resolver。
    val shellHost = remember(host, state, footnote, linkRoute, gallery, selectionHost, footnoteHitAt) {
        object : ReaderShellHost by host {
            override fun requestBubble(hit: CharHit) {
                if (footnote?.onTapChar(hit.offset) == true) {
                    state.dismissBubble()
                    return
                }
                state.showBubble(hit)
                host.requestBubble(hit)
            }

            override fun onCenterTap(x: Float, y: Float, hit: CharHit?) {
                // 脚注优先：路由命中（本线 A7）或注入命中（选中段线接缝 S4）都让位。
                if (hit != null &&
                    (footnote?.onTapChar(hit.offset) == true || footnoteHitAt?.invoke(hit.offset) == true)
                ) {
                    state.dismissBubble()
                    return
                }
                // 已落库高亮优先于气泡（选中段线 W1-L2-4）：点中高亮 → 编辑它，不再查字。
                val existing = hit?.let { selectionHost.hitAt(it.offset) }
                if (existing != null) {
                    state.dismissBubble()
                    selectionHost.editExisting(existing)
                    return
                }
                // 点空白 = 放弃本次选中（旧 ReadView 口径）：先清草稿，避免两套浮层并存。
                if (hit == null && selectionHost.draft != null) {
                    selectionHost.cancel()
                }
                // 图集（C1）在链接之前裁决：图片列与链接列不重叠，图片区更大、先问它更符合直觉。
                if (gallery?.onTapImage(x, y) == true) {
                    state.dismissBubble()
                    return
                }
                // 链接（B1–B4）在气泡之前裁决：字符级上标优先，其后才是几何级链接列。
                if (linkRoute?.onTapLink(x, y) == true) {
                    state.dismissBubble()
                    return
                }
                if (hit != null) state.showBubble(hit) else state.dismissBubble()
                host.onCenterTap(x, y, hit)
            }

            override fun dismissBubble() {
                state.dismissBubble()
                host.dismissBubble()
            }

            // 选中态回灌（选中段线接缝①）：翻页路由的「选中态不抢手势」门禁读本方法。
            override fun isTextSelected(): Boolean =
                selectionHost.draft != null || selectionHost.editingHighlight != null

            // 返回键分层（选中段线接缝表）：批注面板 → 草稿/编辑目标 → 最后才交原链路。
            override fun handleBack(): InkBackResult {
                if (selectionHost.notePanelOpen) {
                    selectionHost.closeNotePanel()
                    return InkBackResult.BubbleDismissed
                }
                if (!selectionHost.isIdle()) {
                    selectionHost.dismissSelection()
                    return InkBackResult.BubbleDismissed
                }
                return host.handleBack()
            }

            // 长按选词（旧 ReadView.onLongPress 口径）：脚注优先，其次编辑已落库高亮，再进选词。
            override fun onCenterLongPress(x: Float, y: Float, hit: CharHit?) {
                state.dismissBubble()
                val offset = hit?.offset ?: return
                if (footnote?.onTapChar(offset) == true || footnoteHitAt?.invoke(offset) == true) {
                    host.onCenterLongPress(x, y, hit)
                    return
                }
                val existingOnLongPress = selectionHost.hitAt(offset)
                if (existingOnLongPress != null) {
                    selectionHost.editExisting(existingOnLongPress)
                    return
                }
                if (selectionHost.beginAt(offset, AppConfig.longPressSelectParagraph)) return
                host.onCenterLongPress(x, y, hit)
            }
        }
    }

    // 朗读字级高亮（D3）：复用引擎原生 `TextPage.upPageAloudSpan` 通道（行/列 isReadAloud
    // → TextLine/TextColumn 既有 drawColor 自绘），不另叠覆盖层、不算字位矩形。
    // 语音前进页未翻时，靠 400ms 采样把页内起始字位推进 Compose 状态，驱动文字面 update 重跑。
    var aloudSpanStart by remember { mutableStateOf<Int?>(null) }
    // 朗读三态镜像：只用于底栏文案与高亮刷新，真值仍在路由核心状态机。
    var aloudState by remember { mutableStateOf(AloudState.Idle) }
    LaunchedEffect(aloudRoute) {
        val route = aloudRoute
        if (route != null) {
            while (true) {
                val snapshot = route.currentSnapshot()
                // 服务被外部（媒体键 / 通知栏 / 系统）停掉时，壳侧标签最多滞后一个采样周期，
                // 这里主动对齐一次，不依赖仓里没有暴露的服务回调（未闭合 #16：服务回收事件未暴露，只能轮询对齐）。
                if (route.state != AloudState.Idle && !snapshot.isRun) {
                    route.reconcile()
                }
                if (aloudState != route.state) aloudState = route.state
                val next = if (route.state == AloudState.Reading) {
                    val page = host.currentTextPage()
                    if (page == null || page.lines.isEmpty() || !snapshot.active) {
                        null
                    } else {
                        InkAloudPageOffsetCore.pageLocalStart(snapshot.chapterStart, page.chapterPosition)
                    }
                } else {
                    null
                }
                if (next != aloudSpanStart) aloudSpanStart = next
                delay(400)
            }
        }
    }

    // 翻页 / 滚动立刻关闭气泡（0ms）
    LaunchedEffect(pageTick, scrollTick) {
        state.dismissBubble()
    }

    // 烛光态回灌（选中段线）：烛光在场时高亮带降饱和偏暖，退出恢复。
    LaunchedEffect(candlelight.enabled) {
        selectionHost.candlelight = candlelight.enabled
    }

    // 章绑定同步（选中段线 W1-L1-4）：换章清选区草稿 / 编辑目标 / 文本流缓存。
    LaunchedEffect(pageTick, scrollTick) {
        selectionHost.syncChapter(ReadBook.curTextChapter?.chapter?.url)
    }

    // 朗读互斥（D2）：气泡 / 脚注浮层在场即暂停朗读；翻页是朗读的自然推进，不打断。
    LaunchedEffect(bubbleContent != null) {
        if (bubbleContent != null) aloudRoute?.onBubbleOpened()
    }
    LaunchedEffect(pageTick) {
        aloudRoute?.onPageTurn()
        // 用户自己翻页 / 进度跳转 → 作废图集跨章待命，避免两段式插曲把读者送到错页。
        gallery?.invalidatePending()
    }
    if (aloudRoute != null && footnote != null) {
        val fnRoute: InkFootnoteRoute = footnote
        val openRoute: InkAloudRoute = aloudRoute
        LaunchedEffect(fnRoute.panelState) {
            if (fnRoute.panelState is FootnoteState.Opened) openRoute.onFootnoteOpened()
        }
    }

    // 宿主气泡内容被外部关闭（返回键 / 翻页 / 进度跳转 / 章切换）时，同步清掉壳侧镜像状态，
    // 避免 state 残留 Visible 锚点；内容非空时不动，展示状态仍由宿主灌入。
    LaunchedEffect(bubbleContent) {
        if (bubbleContent == null) state.dismissBubble()
    }

    // ViewBridge 派发通道：挂 / 摘引擎 View 监听（与 ComposeOverlay 互为等价实现，不是降级档）
    val bridge = remember { ViewGestureBridge(shellHost, bottomBarPx) }
    LaunchedEffect(engineView, dispatchMode) {
        if (dispatchMode == DispatchMode.ViewBridge) {
            bridge.attach(engineView)
        } else {
            bridge.detach(engineView)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE),
    ) {
        val viewW = maxWidth.value
        val viewH = maxHeight.value

        // W23：六槽净宽 dp 表。页眉三槽扣页眉左右 padding、页脚三槽扣页脚左右 padding；
        // 顺序与 InkChromeLayout 槽序号常量一致（页眉 0/1/2，页脚 3/4/5）。槽间空隙
        // 口径 = 0dp：Row 现有 weight 等分，无显式 Spacer / spacedBy（见 Layout 纯函数）。
        // 槽宽一律顶到 MIN_SLOT_WIDTH_DP：预截断在任何屏幕尺寸下都生效（不设"表不达标就关截断"的降级分支）。
        val fontScale = density.fontScale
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
        val slotWidthsDp = headerSlotWidths + footerSlotWidths
        val effectiveSlotWidths = InkChromeLayout.clampedSlotWidths(slotWidthsDp)

        // 字号预算裁决：可用高度 = 视口高 − 自适应保底高；两行总高超预算才降档，
        // 常规排版原样返回 textStyle 实例，行为 0 变化。降档后样式同时供浮层与装饰线 y
        // 使用，同字号保证线不压字。
        // 底栏高度不再单列：底栏占位已叠加进 footerRow.bottomDp（H22），两行总高估算里
        // 已含这 60dp，若这里再传 bottomBarDp 会重复扣减，故固定传 0f。
        // remember 键覆盖全部入参：视口高、样式、两行 padding、底栏可见态、宽度表、字体倍率。
        val fittedStyle = remember(
            maxHeight,
            textStyle,
            headerRow,
            footerRow,
            state.barVisible,
            effectiveSlotWidths,
            fontScale,
        ) {
            InkChromeBudget.fitStyleFor(
                fontSizeSp = textStyle.fontSizeSp,
                preferred = textStyle,
                viewHeightDp = maxHeight.value,
                bottomBarDp = 0f,
                headerTopDp = headerRow.topDp,
                headerBottomDp = headerRow.bottomDp,
                footerTopDp = footerRow.topDp,
                footerBottomDp = footerRow.bottomDp,
            )
        }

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
        InkTextPageSurface(
            host = shellHost,
            pageTick = pageTick,
            aloudSpanStart = aloudSpanStart,
        )

        // 1c) 页眉页脚六槽对位浮层（patch233：六槽 + 占位符真替换；patch235：样式 / 边距接线）；
        // 空白段不落字，不遮翻页手势区。未给六槽快照时回落旧四段口径（patch210 视觉不回退）。
        InkChromeOverlay(
            slots = chromeSlots,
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
            spec = dividerSpec,
            modifier = Modifier.fillMaxSize(),
            headerLineYDp = headerLineYDp,
            footerLineYDp = footerLineYDp,
        )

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
                            },
                        )
                    },
            )
        }

        // 2b) 选区 / 高亮层（来自 patch2xx-选中段来源）：高亮带 + 选区手柄 + 两个动作菜单。
        //     Canvas 不注册指针输入（不吃点击），只有菜单自身区域吃点击，不遮正文单击 / 长按 / 滑动。
        InkSelectionLayer(
            host = selectionHost,
            modifier = Modifier.fillMaxSize(),
            topSafePx = topSafePx,
            chromeFooterInset = chromeFooterInset,
        )

        // 3) 气泡层：定位 / 尖角 / 候选循环由 U5-B 的 InkBubble 按锚点自绘。
        val bubbleState = state.bubbleState
        if (bubbleState is BubbleState.Visible && bubbleContent != null) {
            InkBubble(
                content = bubbleContent,
                anchor = bubbleState.anchor,
                onAction = onBubbleAction,
                onCandidateSelected = onCandidateSelect,
                onDismiss = { shellHost.dismissBubble() },
            )
        }

        // 3b) 脚注浮层（A7）：正文点上标即开，底贴显示原文；有回跳目标才出「返回正文」。
        if (footnote != null) {
            val route: InkFootnoteRoute = footnote
            InkFootnoteOverlay(
                state = route.panelState,
                onClose = { route.close() },
                onBack = if (route.backTarget != null) ({ route.back() }) else null,
                onRef = { id -> route.openById(id) },
            )
        }

        // 3c) 图集浮层（C1/C2）：正文点图即开；位图槽接既有 Glide / ImageProvider 通道，
    //     空图集 / 越界 / 地址空白给可见占位。全屏吃掉点击，避免后层手势遮罩在浮层上又开气泡。
    if (gallery != null) {
        val gRoute: InkImageHitRoute = gallery
        val gState = gRoute.gallery
        if (gState.visible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(gState.visible) {
                        detectTapGestures(onTap = { })
                    },
            ) {
                InkImageGalleryOverlay(
                    state = gState,
                    onDismiss = { gRoute.dismiss() },
                    imageSlot = { InkGalleryImageSlot(state = gState) },
                )
            }
            BackHandler(enabled = true) {
                gRoute.dismiss()
            }
        }
    }

    // 3d) 返回键（A9）：脚注浮层在场时先收摊（有回跳目标先回正文），不退页、不丢读者。
    if (footnote != null) {
        val fnRoute: InkFootnoteRoute = footnote
        BackHandler(enabled = fnRoute.panelState is FootnoteState.Opened) {
            fnRoute.close()
        }
    }

    // 4) 底栏（最顶层，Compose 全吃）
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            InkBottomBar(
                visible = state.barVisible,
                progress = progress,
                onCatalog = onCatalog,
                onTts = { if (aloudRoute != null) aloudRoute.onToggle() else onTts() },
                onMenu = onMenu,
                onSeek = onSeek,
                ttsLabel = when (aloudState) {
                    AloudState.Idle -> "朗读"
                    AloudState.Reading -> "暂停"
                    AloudState.Paused -> "续播"
                },
            )
        }
    }
}
