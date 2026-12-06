package io.legado.app.ui2.reading.skeleton

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 骨架扫光：一道低透明度横带从左向右循环扫过。
 * 幅度克制——高光 alpha 封顶 0.12；过渡钩子无条件注册，`SkinMotion.reduced` 为 true 时
 * 取静止扫光位置、不跑循环（与书架骨架同一降级口径，避免运行时钩子顺序翻转）。
 * 取色只走 [spec] 色板（gold1 高光），组件内不硬编码颜色。
 */
@Composable
fun Modifier.skeletonShimmer(spec: SkinSpec = LocalSkin.current): Modifier {
    val reduced = spec.motion.reduced

    val transition = rememberInfiniteTransition(label = "skeleton-shimmer")
    val animatedSweep by transition.animateFloat(
        initialValue = -0.2f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = spec.motion.durationMedium.coerceAtLeast(1),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "skeleton-shimmer-x",
    )
    val sweep = if (reduced) 0.5f else animatedSweep

    return this.drawWithContent {
        drawContent()
        val bandWidth = size.width * 0.35f
        val bandStart = sweep * size.width - bandWidth
        val highlight = Color(spec.palette.gold1).copy(alpha = 0.12f)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, highlight, Color.Transparent),
                startX = bandStart,
                endX = bandStart + bandWidth,
            ),
        )
    }
}
