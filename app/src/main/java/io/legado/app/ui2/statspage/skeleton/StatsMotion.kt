package io.legado.app.ui2.statspage.skeleton

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

/**
 * 统计页动效预算：卡片错峰入场 + 柱子 / 折线生长曲线。
 *
 * 本对象是纯动效工厂，不读 CompositionLocal；皮肤 [io.legado.app.ui2.skin.model.SkinMotion.reduced]
 * 是否降级由调用方判断：reduced 时调用方应跳过 AnimatedVisibility、把生长值直接置终值。
 */
object StatsMotion {

    /**
     * 第 [index] 张卡片错峰入场：透明度淡入 + 上滑 1/4 高度，入场延迟按索引阶梯递增，
     * 避免三张卡同时弹出。index <0 按 0 处理。
     */
    fun cardEnter(index: Int): EnterTransition {
        val delay = index.coerceAtLeast(0) * STAGGER_MS
        val fadeSpec: FiniteAnimationSpec<Float> =
            tween(delayMillis = delay, durationMillis = CARD_DURATION_MS)
        val slideSpec: FiniteAnimationSpec<IntOffset> =
            tween(delayMillis = delay, durationMillis = CARD_DURATION_MS)
        return fadeIn(animationSpec = fadeSpec) + slideInVertically(
            animationSpec = slideSpec,
            initialOffsetY = { it / 4 },
        )
    }

    /** 柱子 / 折线生长曲线：弹簧回弹，幅度自然不飘；数值取常规档，低端机由调用方降级。 */
    fun barGrow(): AnimationSpec<Float> = spring(
        stiffness = SPRING_STIFFNESS,
        dampingRatio = SPRING_DAMPING,
    )

    private const val STAGGER_MS = 60
    private const val CARD_DURATION_MS = 220
    private const val SPRING_STIFFNESS = 380f
    private const val SPRING_DAMPING = 0.85f
}
