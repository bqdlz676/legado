package io.legado.app.ui2.settingspage.skeleton

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically

/**
 * 设置页动效预算：行进入场与保存按钮回弹弹簧。
 *
 * 纯对象不持 Composable 上下文；系统 / 用户降级（SkinMotion.reduced）由消费方判断，
 * 降级时直接跳过动画、瞬时切换，不在此对象内读 CompositionLocal。
 */
object SettingsMotion {

    /** 条目入场：淡入 + 自下方八分之一行高滑入，避免整页硬切。 */
    fun rowEnter(): EnterTransition = fadeIn() + slideInVertically { it / 8 }

    /** 保存按钮浮现回弹：低阻尼弹簧，轻微过冲后落定；缩放值走 [FiniteAnimationSpec]。 */
    fun saveBounce(): FiniteAnimationSpec<Float> = spring(
        stiffness = SAVE_STIFFNESS,
        dampingRatio = SAVE_DAMPING,
    )

    private const val SAVE_STIFFNESS = 420f
    private const val SAVE_DAMPING = 0.55f
}
