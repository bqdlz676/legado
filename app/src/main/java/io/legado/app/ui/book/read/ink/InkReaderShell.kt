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
 * @param engineView 分页引擎自绘 View，由宿主控制器创建传入。
 * @param host 壳 ↔ 宿主桥接实现。
 * @param bubbleContent 解析出的气泡内容；null 表示无气泡（含兜底 Missing 态）。
 * @param pageTick 翻页计数：变化即关闭气泡。
 * @param scrollTick 滚动计数：变化即关闭气泡。
 * @param candlelight 烛光叠层参数；恒等（关闭）时叠层不绘制，见 [CandlelightOverlay]。
 * @param dispatchMode 触摸派发模式；默认 ComposeOverlay，真机异常时切 ViewBridge。
 * @param onFallback 兜底入口回调（"web" 联网 / "notebook" 生字本）；保留位，
 *                   具体气泡内入口由 U5-B 的 InkBubble 按 allowWebSearch / allowNotebook 唤起。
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
    candlelight: CandlelightParams = CandlelightParams.disabled(),
    onFallback: (String) -> Unit = {},
    dispatchMode: DispatchMode = DispatchMode.ComposeOverlay,
    state: ReaderShellState = rememberReaderShellState(dispatchMode),
    topSafePx: Dp = 0.dp,
    footnote: InkFootnoteRoute? = null,
    linkRoute: InkLinkOpenRoute? = null,
    aloudRoute: InkAloudRoute? = null,
    gallery: InkImageHitRoute? = null,
) {
    val density = LocalDensity.current
    val bottomBarPx = with(density) { InkTokens.BOTTOM_BAR_HEIGHT.toPx() }

    // 壳侧包装：命中先记录锚点（气泡定位用），再交宿主解析 / 关闭。
    // 脚注上标（A7）在气泡之前裁决：点中上标直接开脚注面板，不出气泡、不进 Resolver。
    val shellHost = remember(host, state, footnote, linkRoute, gallery) {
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
                if (hit != null && footnote?.onTapChar(hit.offset) == true) {
                    state.dismissBubble()
                    return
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
                // 这里主动对齐一次，不依赖仓里没有暴露的服务回调（未闭合 #16 的降级口径）。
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

    // ViewBridge 降级通道：挂 / 摘引擎 View 监听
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

        // 1c) 页眉页脚四角对位浮层（patch210 H01/H02/H05）；空白段不落字，不遮翻页手势区。
        InkChromeOverlay(
            segments = chromeSegments,
            modifier = Modifier.fillMaxSize(),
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
