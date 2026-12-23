package io.legado.app.ui2.toc.skeleton

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

/**
 * 目录列表入场动效预算：每行按序号错峰入场。
 * 延迟 = 序号 × 20ms，上限 200ms，避免长目录尾部等太久；
 * 透明度淡入叠加纵向轻抬（行高的 1/8），动效时长走短动效档位。
 * reduced 动效由上层切换瞬时态；本对象只给过渡定义，不读系统降级开关。
 */
object TocMotion {

    /** 错峰入场过渡；[index] 为列表内序号，负值按 0 处理。 */
    fun rowEnter(index: Int): EnterTransition {
        val safeIndex = index.coerceAtLeast(0)
        val delay = (safeIndex * 20).coerceAtMost(200)
        val fadeSpec = tween<Float>(delayMillis = delay, durationMillis = 180)
        val slideSpec = tween<IntOffset>(delayMillis = delay, durationMillis = 180)
        return fadeIn(animationSpec = fadeSpec) +
            slideInVertically(animationSpec = slideSpec, initialOffsetY = { it / 8 })
    }
}
