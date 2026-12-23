package io.legado.app.ui2.importpage.view

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 导入进度条：Canvas 自绘轨道 + 暖金填充 + 流动高光；完成态描金边。
 *
 * [progress] 由上层夹取到 0..1；[done] 为 true 时整圈描金边并停住流动高光。
 * 皮肤动效 reduced 时高光不跑（调用方仍可挂载本件，静态展示终值）。
 * 颜色全部取自皮肤色板，不硬编码。
 */
@Composable
fun ImportProgressBar(
    progress: Float,
    done: Boolean,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val reduced = spec.motion.reduced

    val transition = rememberInfiniteTransition(label = "import-progress-flow")
    val flow by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(spec.motion.durationMedium.coerceAtLeast(1)),
            repeatMode = RepeatMode.Restart,
        ),
        label = "progress-flow",
    )

    Canvas(
        modifier
            .fillMaxWidth()
            .height(BAR_HEIGHT_DP.dp),
    ) {
        val radius = CornerRadius(RADIUS_DP.dp.toPx())
        // 轨道：凹陷纸面底色。
        drawRoundRect(
            color = Color(spec.palette.paperSunken),
            cornerRadius = radius,
        )
        val ratio = progress.coerceIn(0f, 1f)
        if (ratio > 0f) {
            val fillWidth = size.width * ratio
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(spec.palette.gold1),
                        Color(spec.palette.gold2),
                    ),
                ),
                topLeft = Offset(0f, 0f),
                size = Size(fillWidth, size.height),
                cornerRadius = radius,
            )
            // 流动高光：一条暖金半透明带自左向右掠过填充段；reduced / 完成态不跑。
            if (!reduced && !done) {
                val bandX = flow * size.width
                drawRoundRect(
                    color = Color(spec.palette.glowWarm).copy(alpha = FLOW_ALPHA),
                    topLeft = Offset(bandX - BAND_WIDTH_DP.dp.toPx(), 0f),
                    size = Size(BAND_WIDTH_DP.dp.toPx(), size.height),
                    cornerRadius = radius,
                )
            }
        }
        // 完成态：整圈描金边，提示批次收口。
        if (done) {
            drawRoundRect(
                color = Color(spec.palette.gold3),
                cornerRadius = radius,
                style = Stroke(width = BORDER_DP.dp.toPx()),
            )
        }
    }
}

private const val BAR_HEIGHT_DP = 10
private const val RADIUS_DP = 5
private const val BORDER_DP = 1
private const val BAND_WIDTH_DP = 28
private const val FLOW_ALPHA = 0.35f
