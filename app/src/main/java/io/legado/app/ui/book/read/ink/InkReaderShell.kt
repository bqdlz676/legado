package io.legado.app.ui.book.read.ink

import android.view.View
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
 * @param engineView 分页引擎自绘 View，由宿主控制器创建传入。
 * @param host 壳 ↔ 宿主桥接实现。
 * @param bubbleContent 解析出的气泡内容；null 表示无气泡（含兜底 Missing 态）。
 * @param pageTick 翻页计数：变化即关闭气泡。
 * @param scrollTick 滚动计数：变化即关闭气泡。
 * @param candlelight 烛光叠层参数；恒等（关闭）时叠层不绘制，见 [CandlelightOverlay]。
 * @param dispatchMode 触摸派发模式；默认 ComposeOverlay，真机异常时切 ViewBridge。
 * @param topSafePx 顶部安全区（菜单翻到顶部时让位）。
 * @param chromeFooterInset 页眉页脚线的真实页脚行高（菜单贴底时额外让位，默认 0 = 旧行为）。
 * @param footnoteHitAt 脚注标记命中判定（可选注入）。给定后：落点同时命中脚注标记与已落库高亮时，
 *                   脚注优先（小目标、用户意图更精确），由本参数返回 true 即让位；未给定 = 高亮优先（旧行为）。
 * @param onFallback 兜底入口回调（"web" 联网 / "notebook" 生字本）；保留位，
 *                   具体气泡内入口由 U5-B 的 InkBubble 按 allowWebSearch / allowNotebook 唤起。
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
    /**
     * 纸面底色（由主题决定）。null = 沿用既有宣纸底 token，行为与改前完全一致；
     * 只影响壳层背景与引擎 View 的纸面填充，由 [InkReaderBook] 从 `ReaderTheme` 传入。
     */
    pageBackground: Long? = null,
    onFallback: (String) -> Unit = {},
    dispatchMode: DispatchMode = DispatchMode.ComposeOverlay,
    state: ReaderShellState = rememberReaderShellState(dispatchMode),
    topSafePx: Dp = 0.dp,
    // 页眉页脚线注入的真实页脚行高：给定后菜单整体上移让位，默认 0 等价旧行为。
    chromeFooterInset: Dp = 0.dp,
    footnoteHitAt: ((Int) -> Boolean)? = null,
    /**
     * 选区宿主回写槽（N05 最后一跳）：组合后把壳内 [selectionHost] 交给宿主（Activity /
     * 控制器）；缺省为空操作。宿主经此转发选区 / 高亮回调，不在壳内另存第二份真值。
     */
    onSelectionHostReady: ((InkSelectionHost) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val bottomBarPx = with(density) { InkTokens.BOTTOM_BAR_HEIGHT.toPx() }

    // N05 选区来源：字位表 / 正文 / 标题长度全部现取（引擎当前页 + ReadBook），不存第二份真值。
    // 随 engineView 记住一次；引擎换 View 才重建（重排不换 View，页对象由 engineView.page 现取）。
    val selectionHost = remember(engineView) {
        InkSelectionHost(
            pageProvider = { (engineView as? VerticalPageView)?.page },
            appContext = engineView.context.applicationContext,
        )
    }

    // 回写选区宿主给宿主侧：Activity 回调经控制器字段触达选区入口；重复组合幂等覆盖同一实例。
    SideEffect { onSelectionHostReady?.invoke(selectionHost) }

    // 壳侧包装：命中先记录锚点（气泡定位用），再交宿主解析 / 关闭。
    val shellHost = remember(host, state, selectionHost, footnoteHitAt) {
        object : ReaderShellHost by host {
            override fun requestBubble(hit: CharHit) {
                state.showBubble(hit)
                host.requestBubble(hit)
            }

            override fun onCenterTap(x: Float, y: Float, hit: CharHit?) {
                // 已有高亮优先（W1-L2-4）：点中已落库高亮 → 绑编辑目标、出高亮动作菜单，
                // 不再走查字气泡；未命中（留白 / 标题字 / 未排版 / 别处）回落既有单击路径。
                // 脚注优先（接缝 S4）：脚注标记是更小的目标，用户点它通常就是要看注；
                // 由脚注线注入 footnoteHitAt 后自动让位，未注入时保持旧行为（高亮优先）。
                if (hit != null && footnoteHitAt?.invoke(hit.offset) == true) {
                    return
                }
                val existing = hit?.let { selectionHost.hitAt(it.offset) }
                if (existing != null) {
                    state.dismissBubble()
                    selectionHost.editExisting(existing)
                    return
                }
                // 点空白/留白 = 放弃本次选中（旧 ReadView 口径：点空白取消选区），
                // 有草稿时先清草稿再交给原单击路径，避免「草稿挂着、又弹了气泡」两套浮层并存。
                if (hit == null && selectionHost.draft != null) {
                    selectionHost.cancel()
                }
                if (hit != null) state.showBubble(hit) else state.dismissBubble()
                host.onCenterTap(x, y, hit)
            }

            override fun dismissBubble() {
                state.dismissBubble()
                host.dismissBubble()
            }

            // 选中态回灌（接缝表冲突①）：翻页 / 九宫路由的「选中态不抢手势」门禁读的是本方法，
            // 旧实现恒 false → 选区在场时翻页仍会抢手势。这里回真实状态，路由侧零改动。
            override fun isTextSelected(): Boolean =
                selectionHost.draft != null || selectionHost.editingHighlight != null

            // 返回键层级（接缝表）：页内还有选区 / 编辑目标时，先消化它们，不退出阅读。
            override fun handleBack(): InkBackResult {
                // 一级：批注面板开着 → 只关面板，编辑目标与草稿都留着（面板是叠在编辑态上的一层）。
                if (selectionHost.notePanelOpen) {
                    selectionHost.closeNotePanel()
                    return InkBackResult.BubbleDismissed
                }
                // 二级：草稿 / 编辑目标在场 → 一次清场（草稿 + 编辑目标），不退出阅读。
                if (!selectionHost.isIdle()) {
                    selectionHost.dismissSelection()
                    return InkBackResult.BubbleDismissed
                }
                return host.handleBack()
            }

            // 中区长按进入选词（旧 ReadView.onLongPress 口径）：落点命中正文字位才进选区；
            // 命中标题字 / 留白 / 未排版时放行原通道，不抢手势、不出气泡。
            override fun onCenterLongPress(x: Float, y: Float, hit: CharHit?) {
                state.dismissBubble()
                val offset = hit?.offset ?: return
                // 脚注优先（与点击路径同序）：长按脚注标记仍交回原通道，不因高亮/选区拦截。
                if (footnoteHitAt?.invoke(offset) == true) {
                    host.onCenterLongPress(x, y, hit)
                    return
                }
                // 长按已落库高亮 = 想编辑它，不是想重新选一段（旧面 TextActionMenu 口径，W14-A D-2）。
                val existing = selectionHost.hitAt(offset)
                if (existing != null) {
                    selectionHost.editExisting(existing)
                    return
                }
                if (selectionHost.beginAt(offset, AppConfig.longPressSelectParagraph)) return
                host.onCenterLongPress(x, y, hit)
            }
        }
    }

    // 翻页 / 滚动立刻关闭气泡（0ms）
    LaunchedEffect(pageTick, scrollTick) {
        state.dismissBubble()
    }

    // 烛光态回灌（观感 P1-7）：烛光在场时高亮带降饱和偏暖，退出即恢复。
    LaunchedEffect(candlelight.enabled) {
        selectionHost.candlelight = candlelight.enabled
    }

    // 章绑定同步（W1-L1-4）：换章即清选区草稿 / 编辑目标 / 文本流缓存（三者都带章内偏移，
    // 跨章残留会指向另一章同名位置）；同章翻页为幂等空操作。
    LaunchedEffect(pageTick, scrollTick) {
        selectionHost.syncChapter(ReadBook.curTextChapter?.chapter?.url)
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
            .background(
                if (pageBackground == null) InkTokens.BG_PAGE else Color(pageBackground),
            ),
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

        // 2b) 选区 / 高亮层（N05）：高亮带 + 选区手柄 + 两个动作菜单。
        //     叠在手势遮罩之上：Canvas 不注册指针输入（不吃点击），只有菜单自身区域吃点击，
        //     因此不会遮挡正文的单击 / 长按 / 滑动；底栏仍在其上，菜单自动让出 60dp。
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
