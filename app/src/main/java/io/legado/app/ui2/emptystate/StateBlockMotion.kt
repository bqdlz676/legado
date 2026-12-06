package io.legado.app.ui2.emptystate

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * 兜底块入场规格：淡入时长 + 上抬位移 + 弹簧参数。纯数值部分可在本地单测逐例核对；
 * 降级（reduced）时位移归零、时长归零，退化为瞬时切换，不抛异常。
 *
 * @param fadeDurationMs 淡入时长（毫秒）。
 * @param riseOffsetPx 入场上抬位移（像素），落定后归 0。
 * @param springStiffness 弹簧刚度，必须 ≥0。
 * @param springDamping 弹簧阻尼比，必须 ≥0。
 */
data class BlockMotionSpec(
    val fadeDurationMs: Int,
    val riseOffsetPx: Int,
    val springStiffness: Float,
    val springDamping: Float,
) {

    /** 非法值回落 + 降级归一：刚度 / 阻尼不为负；reduced 时时长与位移全部归 0。 */
    fun normalized(reduced: Boolean): BlockMotionSpec {
        val stiffness = springStiffness.coerceAtLeast(0f)
        val damping = springDamping.coerceAtLeast(0f)
        val offset = if (reduced) 0 else riseOffsetPx.coerceAtLeast(0)
        val duration = if (reduced) 0 else fadeDurationMs.coerceAtLeast(0)
        return copy(
            fadeDurationMs = duration,
            riseOffsetPx = offset,
            springStiffness = stiffness,
            springDamping = damping,
        )
    }

    companion object {
        /** 默认入场：短淡入 + 十二像素上抬 + 低刚度回弹。 */
        val Default: BlockMotionSpec = BlockMotionSpec(
            fadeDurationMs = FADE_DURATION_MS,
            riseOffsetPx = RISE_OFFSET_PX,
            springStiffness = SPRING_STIFFNESS,
            springDamping = SPRING_DAMPING,
        )

        private const val FADE_DURATION_MS: Int = 220
        private const val RISE_OFFSET_PX: Int = 12
        private const val SPRING_STIFFNESS: Float = 300f
        private const val SPRING_DAMPING: Float = 0.7f
    }
}

/**
 * 兜底块动效工厂：纯对象不读 CompositionLocal；降级开关由消费方传入 [rememberSpec]。
 */
object StateBlockMotion {

    /** 记住归一后的规格；reduced 变化时重算。 */
    @Composable
    fun rememberSpec(reduced: Boolean = false): BlockMotionSpec =
        remember(reduced) { BlockMotionSpec.Default.normalized(reduced) }

    /** 淡入曲线：按时长走直线插值；reduced 下时长为 0，即瞬切。 */
    fun fadeIn(spec: BlockMotionSpec): FiniteAnimationSpec<Float> = tween(spec.fadeDurationMs)

    /** 上抬回弹弹簧：刚度 / 阻尼取自规格，阻尼为 0 时由 Compose 弹簧自身兜底。 */
    fun riseSpring(spec: BlockMotionSpec): FiniteAnimationSpec<Float> = spring(
        stiffness = spec.springStiffness,
        dampingRatio = spec.springDamping,
    )
}
