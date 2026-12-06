package io.legado.app.ui2.importpage.skeleton

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically

/**
 * 导入页动效预算：条目错峰入场 + 完成打勾回弹弹簧。
 *
 * 纯对象不持 Composable 上下文；皮肤 [io.legado.app.ui2.skin.model.SkinMotion.reduced]
 * 是否降级由消费方判断：reduced 时跳过动画、直接置终值，本对象不读 CompositionLocal。
 */
object ImportMotion {

    /**
     * 第 [index] 行入场：淡入 + 自下方轻滑；入场延迟按索引阶梯递增，避免整列硬切。
     * index <0 按 0 处理。
     */
    fun rowEnter(index: Int): EnterTransition {
        val delay = index.coerceAtLeast(0) * STAGGER_MS
        return fadeIn() + slideInVertically(
            animationSpec = tween(delayMillis = delay),
            initialOffsetY = { it / 8 },
        )
    }

    /** 完成打勾浮现回弹：低阻尼弹簧，轻微过冲后落定；缩放值走 [FiniteAnimationSpec]。 */
    fun doneCheckBounce(): FiniteAnimationSpec<Float> = spring(
        stiffness = CHECK_STIFFNESS,
        dampingRatio = CHECK_DAMPING,
    )

    private const val STAGGER_MS = 50
    private const val CHECK_STIFFNESS = 420f
    private const val CHECK_DAMPING = 0.55f
}
