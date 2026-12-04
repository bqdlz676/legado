package io.legado.app.ui.card

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * 卡片按压 / 入场动效集中件（W-364）。
 *
 * 节奏参数不另立第二套：弹簧阻尼 / 刚度直接复用基座 [CardTokens.cardSpringDamping] /
 * [CardTokens.cardSpringStiffness]（0.80 / 360），与 CardBase 阴影抬升、BookCard /
 * ClassicCard 前倾同一条曲线；本件只收口按压缩放 / 压淡与入场浮入的数值和修饰符装配。
 *
 * 性能口径：数值量一律走 [animateFloatAsState]，变换只落在 [graphicsLayer]（本件经组合方层装配）；
 * 入场 [Animatable] 经 [remember] 单例化（每槽位一次，非每帧 new），[LaunchedEffect] 仅一次性
 * animateTo 落定，不做轮询；列表滚动时重组只重算 layer 参数，不重建卡面内容。
 */
object CardMotion {

    /** 按下缩放 0.97：手指压下卡片微收，松开弹簧回弹到 1；适用：九张已接卡统一按压手感。 */
    const val PressedScale: Float = 0.97f

    /** 静止缩放 1；适用：未按压 / 回弹落定态。 */
    const val RestScale: Float = 1f

    /** 按下压淡 0.95：轻微降透明度配合下压，不做重度压黑；适用：按压次级反馈。 */
    const val PressedAlpha: Float = 0.95f

    /** 静止透明度 1；适用：未按压态。 */
    const val RestAlpha: Float = 1f

    /** 入场起始缩放 0.94：浮入由小比例起幅，落定到 1；适用：卡片首次进屏。 */
    const val EntranceFromScale: Float = 0.94f

    /** 入场起始透明度 0.35：与小比例同步淡入，落定到 1；适用：避免整卡硬切闪现。 */
    const val EntranceFromAlpha: Float = 0.35f
}

/**
 * 按压态事实源持有者：每张可按卡只建一个；阴影（经 [CardState.Pressed] 交给 CardBase）
 * 与图层缩放 / 压淡都从这一个布尔派生，手势层不自持第二套按压状态。
 */
@Composable
fun rememberCardPressState(): MutableState<Boolean> = remember { mutableStateOf(false) }

/**
 * 按压缩放弹簧值：仅 [CardState.Pressed] 取 [CardMotion.PressedScale]，其余态取 [CardMotion.RestScale]；
 * 曲线走基座 token spring，松开回弹带一丝阻尼回弹，不用 tween 冒充。
 */
@Composable
fun cardPressScale(state: CardState): Float = animateFloatAsState(
    targetValue = if (state == CardState.Pressed) CardMotion.PressedScale else CardMotion.RestScale,
    animationSpec = spring(
        dampingRatio = CardTokens.cardSpringDamping,
        stiffness = CardTokens.cardSpringStiffness,
    ),
    label = "cardPressScale",
).value

/**
 * 按压压淡弹簧值：仅 [CardState.Pressed] 取 [CardMotion.PressedAlpha]，其余态取 [CardMotion.RestAlpha]；
 * 与缩放同曲线，视觉上是同一次下压动作。
 */
@Composable
fun cardPressAlpha(state: CardState): Float = animateFloatAsState(
    targetValue = if (state == CardState.Pressed) CardMotion.PressedAlpha else CardMotion.RestAlpha,
    animationSpec = spring(
        dampingRatio = CardTokens.cardSpringDamping,
        stiffness = CardTokens.cardSpringStiffness,
    ),
    label = "cardPressAlpha",
).value

/** 入场浮入结果：[scale] 落定 1，[alpha] 落定 1；由 [rememberCardEntrance] 驱动。 */
class CardEntrance(
    val scale: Float,
    val alpha: Float,
)

/**
 * 入场浮入进度：一次性 spring 从 [CardMotion.EntranceFromScale] / [CardMotion.EntranceFromAlpha]
 * 落定到 1。Animatable 经 remember 单例化；LaunchedEffect 只跑一次 animateTo，不轮询、不挂帧循环。
 */
@Composable
fun rememberCardEntrance(): CardEntrance {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = CardTokens.cardSpringDamping,
                stiffness = CardTokens.cardSpringStiffness,
            ),
        )
    }
    val p = progress.value.coerceIn(0f, 1f)
    return CardEntrance(
        scale = CardMotion.EntranceFromScale + (CardMotion.RestScale - CardMotion.EntranceFromScale) * p,
        alpha = CardMotion.EntranceFromAlpha + (CardMotion.RestAlpha - CardMotion.EntranceFromAlpha) * p,
    )
}

/**
 * 按压手势装配：onPress 区间写入共享按压持有者，松开复位；onTap 触发 onClick。
 * 手势只产生「按下 / 松开」事件，不自行判定卡片五态；Pressed 语义由组合方把持有者
 * 派生为 [CardState.Pressed] 后交给 CardBase。不挂 Material ripple，与墨触无涟漪口径一致。
 *
 * @param pressed 按压状态持有者；由 [rememberCardPressState] 建槽位状态，本修饰符只读写。
 * @param onClick 点按回调；null 表示该卡仅接收按压态、不导航。
 */
fun Modifier.cardPressGesture(
    pressed: MutableState<Boolean>,
    onClick: (() -> Unit)?,
): Modifier = this.pointerInput(Unit) {
    detectTapGestures(
        onPress = {
            pressed.value = true
            tryAwaitRelease()
            pressed.value = false
        },
        onTap = { onClick?.invoke() },
    )
}
