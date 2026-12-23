package io.legado.app.ui2.toc.skeleton

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 目录加载骨架：12 行灰条呼吸（透明度循环起伏），行数与真实目录量级对齐。
 * 灰条取 `paperSunken`；`SkinMotion.reduced` 为 true 时呼吸静止在中段透明度，灰条仍在，不留空白。
 */
@Composable
fun TocSkeleton(modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    val transition = rememberInfiniteTransition(label = "toc-skeleton")
    val animatedAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = spec.motion.durationMedium.coerceAtLeast(1),
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "toc-skeleton-alpha",
    )
    val breath = if (spec.motion.reduced) 0.5f else animatedAlpha

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(spec.palette.paperBase))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(12) { index ->
            val fraction = when (index % 3) {
                0 -> 0.6f
                1 -> 0.85f
                else -> 0.72f
            }
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(16.dp)
                    .background(
                        Color(spec.palette.paperSunken).copy(alpha = breath),
                        RoundedCornerShape(4.dp),
                    ),
            )
        }
    }
}
