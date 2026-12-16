package io.legado.app.ui.components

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 加载指示器共享实现（切片-15「三个竖排云灰小点依次亮灭 600ms 循环，不放菊花」）。
 *
 * 单源口径（避免各页面再分叉出第五种加载点）：
 * - 点数 / 整圈时长取 [ComponentPalette.LOADER_DOT_COUNT] / [ComponentPalette.LOADER_DOT_CYCLE_MS]；
 * - 三点共享同一 600ms sweep，相位差 1/3 周期；不再各挂一条重复动画（否则重复周期会被
 *   delay 拉成 200/400/600ms 而脱拍）；
 * - 颜色默认云灰 [ComponentTokens.textTertiary]，竖排（Column），不在组件内另造色值 / 时长。
 */
@Composable
fun LoaderDots(
    modifier: Modifier = Modifier,
    dotColor: Color = ComponentTokens.textTertiary,
    dotSize: Dp = 8.dp,
    spacing: Dp = 6.dp,
) {
    val transition = rememberInfiniteTransition(label = "loaderDots")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = ComponentPalette.LOADER_DOT_CYCLE_MS,
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "loaderDotsSweep",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        repeat(ComponentPalette.LOADER_DOT_COUNT) { index ->
            val phase = (sweep + index.toFloat() / ComponentPalette.LOADER_DOT_COUNT) % 1f
            val alpha = loaderDotAlpha(phase)
            Box(
                Modifier
                    .size(dotSize)
                    .clip(RoundedCornerShape(50))
                    .background(dotColor.copy(alpha = alpha)),
            )
            if (index < ComponentPalette.LOADER_DOT_COUNT - 1) {
                Spacer(Modifier.height(spacing))
            }
        }
    }
}

/** 单粒在 1/3 相位窗口内前半程升到 1、后半程回落常驻；窗口外保持常驻，避免三点全灭出现空白。 */
private fun loaderDotAlpha(phase: Float): Float {
    val window = 1f / ComponentPalette.LOADER_DOT_COUNT
    if (phase >= window) return IDLE_ALPHA
    val t = phase / window
    val rise = if (t < 0.5f) t * 2f else (1f - t) * 2f
    return IDLE_ALPHA + (1f - IDLE_ALPHA) * rise
}

/** 未亮时点的常驻透明度，避免三点全灭时出现空白。 */
private const val IDLE_ALPHA: Float = 0.25f
