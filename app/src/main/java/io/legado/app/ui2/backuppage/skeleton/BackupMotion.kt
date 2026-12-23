package io.legado.app.ui2.backuppage.skeleton

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * 备份页动效预算：进度条流动光带与完成对勾回弹。
 *
 * 纯对象不持 Composable 上下文；系统 / 用户降级（SkinMotion.reduced）由消费方判断，
 * 降级时直接跳过动画、瞬时切换，不在此对象内读 CompositionLocal。
 */
object BackupMotion {

    /**
     * 进度条流动：光带沿轨道往复平移，时长取长档；
     * 消费方在 infinite transition 里套 [RepeatMode.Restart] 循环。
     */
    fun barFlow(): InfiniteRepeatableSpec<Float> = infiniteRepeatable(
        animation = tween(FLOW_DURATION_MS),
        repeatMode = RepeatMode.Reverse,
    )

    /** 完成对勾浮现回弹：低阻尼弹簧，轻微过冲后落定；缩放值走 [FiniteAnimationSpec]。 */
    fun checkBounce(): FiniteAnimationSpec<Float> = spring(
        stiffness = CHECK_STIFFNESS,
        dampingRatio = CHECK_DAMPING,
    )

    private const val FLOW_DURATION_MS = 1200
    private const val CHECK_STIFFNESS = 420f
    private const val CHECK_DAMPING = 0.55f
}
