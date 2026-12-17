package io.legado.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.host.SheetHostContract
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * BottomSheet 半屏 Sheet：磨砂半透底 + 金杠拖拽指示器 + 30% / 60% / 90% 三段高度，
 * spring 升起 250ms，跟手下拉关闭，背后茶玻遮罩联动，未过阈值关闭回弹。
 *
 * 七态由内容槽承载：默认 / 加载 / 空数据 / 离线；悬浮 / 点击 / 禁用体现在槽内按钮。
 * 平台真实 backdrop blur 由窗口层（Android window blur behind）mediate，本组件只给
 * 磨砂半透底色 + 金色 1px 顶边 + 细分隔线，不依赖 WebView。
 */
object SheetDetent {

    /** 三段高度占屏高比例 */
    val fractions: List<Float> = ComponentPalette.sheetDetents

    /** 最接近的分段比例 */
    fun nearest(fraction: Float): Float {
        val clamped = fraction.coerceIn(fractions.first(), fractions.last())
        return fractions.minBy { abs(it - clamped) }
    }

    /**
     * 是否关闭：拖出高度低于低段阈值，或下拉速度足够快。
     * @param fraction 当前高度占屏比例
     * @param velocityPxPerSec 垂直下拉速度（正值向下）
     */
    fun shouldDismiss(fraction: Float, velocityPxPerSec: Float): Boolean {
        val low = fractions.first()
        return fraction < low - ComponentPalette.SHEET_LOW_OVERSHOOT ||
            (fraction < low && velocityPxPerSec > SheetHostContract.Contract.DISMISS_VELOCITY_PX_PER_SEC)
    }

    /** 遮罩透明度与 Sheet 升起进度联动（0 落下 → 1 全升） */
    fun maskAlpha(progress: Float): Float = progress.coerceIn(0f, 1f)

    /** 入参 detent 合法性收口：非法值回落到中段 60% */
    fun normalize(detent: Float): Float = fractions.firstOrNull { abs(it - detent) < 0.01f } ?: fractions[1]
}

/**
 * B19 浮层离线分支动作裁决（纯函数 / 纯数据，普通 JVM 单测可断言，不依赖 Compose）。
 *
 * 背景：BottomSheet / HalfSheet 是通用浮层组件，自身不持有数据与网络请求，离线「重试」
 * 的真实发起函数在宿主侧。
 *  - [Wired]：宿主传入了重试 / 刷新回调，离线「重试」按钮接到该回调；点击经
 *    [InkEmptyState.onAction] → [InkButton.onClick] → `rememberInkGesture` 手势链路上溯到宿主发起函数；
 *  - [HintOnly]：宿主未传回调（null），组件内没有可接的重试入口；按 B19 判据 3 不得保留
 *    「可点但空动作」，回落到纯提示文案（不渲染操作按钮），不抛异常、不静默挂空 lambda。
 */
internal sealed interface SheetOfflineAction {
    /** 已接到宿主重试回调；[onAction] 即重试 / 刷新入口，不是空 lambda。 */
    data class Wired(val onAction: () -> Unit) : SheetOfflineAction

    /** 无可接回调：纯提示兜底，无操作按钮。 */
    data object HintOnly : SheetOfflineAction
}

/** 离线分支动作裁决：非空回调接 [SheetOfflineAction.Wired]，null 回落 [SheetOfflineAction.HintOnly]。 */
/**
 * 离线动作的两分支（有重试 / 纯提示）。
 *
 * 〔现状：判定已由 [SheetSlot.resolve] 接管，本函数保留是为了不删既有断言〕
 * `SheetOfflineActionTest` 五例仍在测它；渲染侧已改成"读 `SheetSlot.Offline.onAction` 是否为 null"。
 * 两者表达同一件事，属于过渡期双份——下一轮把测试迁到 [SheetSlot] 后即可删本函数，
 * 在那之前**不许**新增调用点，否则同一条规矩又会分两处判。
 */
internal fun resolveSheetOfflineAction(onRetry: (() -> Unit)?): SheetOfflineAction =
    if (onRetry != null) SheetOfflineAction.Wired(onRetry) else SheetOfflineAction.HintOnly

@Composable
fun InkBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    initialDetent: Float = ComponentPalette.SHEET_DETENT_MID,
    state: ComponentVisualState = ComponentVisualState.DEFAULT,
    title: String = "",
    // B19：宿主重试 / 刷新入口；null 表示本浮层无可接回调，离线分支回落纯提示（判据 3）。
    onRetry: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    var detent by remember { mutableStateOf(SheetDetent.normalize(initialDetent)) }
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    var dragOffsetPx by remember { mutableStateOf(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // 当前皮肤色板：描边色走皮肤 stroke 槽，随皮肤切换；其余取组件库语义 token。
    val spec = LocalSkin.current

    LaunchedEffect(visible) {
        // 升起 / 回落均走 spring 物理（面板弹簧），阻尼刚度可调，不用固定时长遮罩补间。
        // 旧 EasternTokens.panelSpring() 收口为组件库 sheetSpring（阻尼 0.72 / 刚度 320，弹簧档原值保留）。
        progress.animateTo(if (visible) 1f else 0f, ComponentTokens.sheetSpring())
    }

    if (progress.value == 0f && !visible) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .alpha(progress.value),
    ) {
        val maxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }

        // 背后茶玻遮罩，点击关闭
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    // 旧 EasternTokens.scrim 换组件库 bgOverlay（墨 45%）；透明度随升起进度联动，口径逐条保留。
                    ComponentTokens.bgOverlay.copy(alpha = SheetDetent.maskAlpha(progress.value)),
                )
                .then(rememberInkGesture(enabled = true, onClick = onDismiss).gestureModifier),
        )

        val sheetHeightPx = (maxHeightPx * detent - dragOffsetPx).coerceIn(
            maxHeightPx * ComponentPalette.SHEET_DETENT_LOW * 0.6f,
            maxHeightPx,
        )
        val sheetHeightDp = with(LocalDensity.current) { sheetHeightPx.toDp() }
        val sheetShape = RoundedCornerShape(
            topStart = ComponentTokens.sheetRadius,
            topEnd = ComponentTokens.sheetRadius,
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetHeightDp)
                // 磨砂毛玻璃：真实层模糊（API 31+ RenderEffect/BlurEffect，12dp）+ 暖金描边；
                // 不用半透明纯色冒充磨砂。入场弹簧进度派生上浮位移。
                .frostGlass(sheetShape)
                // 旧 EasternTokens.goldStroke 换当前皮肤 strokeHairline 发丝描边；1dp 线宽与 sheetShape 圆角原样保留。
                .border(1.dp, Color(spec.palette.strokeHairline), sheetShape)
                .graphicsLayer { translationY = (1f - progress.value) * 120f }
                .safeDrawingPadding(),
        ) {
            // 金杠拖拽指示器
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .width(ComponentTokens.sheetGrabberWidth)
                        .height(ComponentTokens.sheetGrabberHeight)
                        .clip(RoundedCornerShape(50))
                        // 旧 EasternTokens.gold 换组件库品牌金 brandGold；横杠宽 / 高尺寸档保留。
                        .background(ComponentTokens.brandGold),
                )
            }

            if (title.isNotBlank()) {
                androidx.compose.foundation.text.BasicText(
                    text = title,
                    style = TextStyle(
                        // 旧 EasternTokens.ink 换组件库主文字 textPrimary；17sp 衬线版式保留。
                        color = ComponentTokens.textPrimary,
                        fontSize = 17.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            val draggableState = rememberDraggableState { delta ->
                // 跟手：上滑 delta<0 抬高，下滑 delta>0 压低
                dragOffsetPx = (dragOffsetPx - delta).coerceAtLeast(0f)
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .draggable(
                        state = draggableState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            // 分母兜底 1px：测量高度尚未成型/被压成 0 的坏帧避免除零出 NaN/±Inf（core 的 Drag 守卫只挡 NaN 不挡 Inf，本路径直连本地判定、不经 core reducer）。
                            val fraction = sheetHeightPx / maxHeightPx.coerceAtLeast(1f)
                            if (SheetDetent.shouldDismiss(fraction, velocity)) {
                                onDismiss()
                            } else {
                                detent = SheetDetent.nearest(fraction)
                            }
                            val start = dragOffsetPx
                            scope.launch {
                                val anim = Animatable(start)
                                anim.animateTo(0f, ComponentTokens.sheetSpring()) {
                                    dragOffsetPx = value
                                }
                            }
                        },
                    )
                    .padding(horizontal = 16.dp)
                    .alpha(state.contentAlpha),
            ) {
                // B8：判定交给 SheetSlot.resolve（纯函数、可断言），这里只按槽位画。
                when (val slot = SheetSlot.resolve(state, onRetry)) {
                    SheetSlot.Loading -> Column(Modifier.padding(16.dp)) {
                        InkLoadingDots()
                    }
                    SheetSlot.Empty -> InkEmptyState(message = "暂无相关内容", compact = true)
                    is SheetSlot.Offline -> {
                        val action = slot.onAction
                        if (action == null) {
                            // B19 判据 3：无可接重试回调，动作标签置空 → 不渲染可点按钮，纯提示兜底。
                            InkEmptyState(
                                message = "当前离线，展示缓存内容",
                                compact = true,
                                offline = true,
                                actionLabel = "",
                            )
                        } else {
                            // B19 判据 1/2：宿主重试回调原样接到空态动作入口，点击上溯到宿主发起函数。
                            InkEmptyState(
                                message = "当前离线，展示缓存内容",
                                compact = true,
                                offline = true,
                                onAction = action,
                            )
                        }
                    }
                    SheetSlot.Content -> content()
                }
            }
        }
    }
}
