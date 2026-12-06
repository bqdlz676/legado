package io.legado.app.ui2.sourcepage.skeleton

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically

/**
 * 书源页动效档：详情抽屉升起 / 回落 + 状态点闪动 + 开关回弹弹簧。
 *
 * 纯动效工厂，不读 CompositionLocal；皮肤 [io.legado.app.ui2.skin.model.SkinMotion.reduced]
 * 是否降级由调用方判断：reduced 时调用方应跳过 AnimatedVisibility、把动画值直接置终值。
 * 未引 material3 动效包，只用 compose 基础动画原语。
 */
object SourceMotion {

    /** 抽屉升起：260ms 淡入 + 自屏底整高滑入。 */
    fun sheetEnter(): EnterTransition =
        fadeIn(tween(DURATION_MS)) +
            slideInVertically(tween(DURATION_MS)) { fullHeight -> fullHeight }

    /** 抽屉回落：260ms 淡出 + 自屏底整高滑出。 */
    fun sheetExit(): ExitTransition =
        fadeOut(tween(DURATION_MS)) +
            slideOutVertically(tween(DURATION_MS)) { fullHeight -> fullHeight }

    /**
     * 状态点闪动：透明度在低 / 高之间往复；时长取短档。
     * 供行内状态点呼吸循环使用，reduced 动效时调用方不挂本循环。
     */
    fun dotBlink(): AnimationSpec<Float> = infiniteRepeatable(
        animation = tween(BLINK_MS),
        repeatMode = RepeatMode.Reverse,
    )

    /** 开关 / 胶囊按压回弹：弹簧刚度与阻尼取常规档，自然不飘。 */
    fun knobSpring(): AnimationSpec<Float> = spring(
        stiffness = SPRING_STIFFNESS,
        dampingRatio = SPRING_DAMPING,
    )

    private const val DURATION_MS = 260
    private const val BLINK_MS = 900
    private const val SPRING_STIFFNESS = 380f
    private const val SPRING_DAMPING = 0.85f
}
