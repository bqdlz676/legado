package io.legado.app.ui2.statspage.view

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.statspage.state.DayPoint

/**
 * 阅读趋势折线图：Canvas 自绘折线 + 面积渐变 + 峰值标注，不引图表库。
 *
 * 坐标：日序在横轴上等距铺开，纵轴按区间最大分钟归一；峰值日画圆点并在顶部标注「峰值 X 分钟」。
 * 颜色取皮肤色板：折线 accent，面积 accent 自上而下淡到透明，标注 textSecondary；不硬编码。
 *
 * 无数据兜底：入参点数少于 2 时不画折线，改画一条基线细线，并在居中位置提示「数据不足」；
 * 空表 / 单点都走这条基线分支，不出现空图框。
 */
@Composable
fun TrendChart(
    points: List<DayPoint>,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val accent = Color(spec.palette.accent)
    val secondary = Color(spec.palette.textSecondary)

    Box(
        modifier
            .fillMaxWidth()
            .height(CHART_DP.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (points.size < MIN_POINTS) {
            // 数据不足：基线 + 提示文案，不画折线与面积。
            Canvas(Modifier.fillMaxWidth().height(CHART_DP.dp)) {
                val y = size.height * 0.6f
                drawLine(
                    color = Color(spec.palette.strokeHairline),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            BasicText(
                text = "数据不足",
                style = TextStyle(color = secondary, fontSize = 13.sp * spec.type.scale),
            )
            return
        }

        val maxMinutes = points.maxOf { it.minutes.coerceAtLeast(0) }.coerceAtLeast(1)
        val peak = points.maxBy { it.minutes.coerceAtLeast(0) }

        Canvas(Modifier.fillMaxWidth().height(CHART_DP.dp)) {
            val n = points.size
            val pad = PAD_DP.dp.toPx()
            val bottom = size.height - pad
            val top = pad
            val plotH = (bottom - top).coerceAtLeast(1f)

            fun xAt(i: Int): Float =
                if (n == 1) size.width / 2f else pad + (size.width - pad * 2) * i / (n - 1)

            fun yAt(minutes: Int): Float {
                val ratio = minutes.coerceAtLeast(0).toFloat() / maxMinutes
                return bottom - ratio * plotH
            }

            val line = Path()
            val area = Path()
            points.forEachIndexed { i, p ->
                val x = xAt(i)
                val y = yAt(p.minutes)
                if (i == 0) {
                    line.moveTo(x, y)
                    area.moveTo(x, bottom)
                    area.lineTo(x, y)
                } else {
                    line.lineTo(x, y)
                    area.lineTo(x, y)
                }
            }
            area.lineTo(xAt(n - 1), bottom)
            area.close()

            drawPath(
                path = area,
                brush = Brush.verticalGradient(
                    colors = listOf(accent.copy(alpha = AREA_TOP_ALPHA), accent.copy(alpha = AREA_BOTTOM_ALPHA)),
                ),
            )
            drawPath(
                path = line,
                color = accent,
                style = Stroke(strokeWidth = LINE_DP.dp.toPx()),
            )

            // 峰值日标注点。
            val peakIndex = points.indexOf(peak)
            drawCircle(
                color = Color(spec.palette.gold2),
                radius = PEAK_RADIUS_DP.dp.toPx(),
                center = Offset(xAt(peakIndex), yAt(peak.minutes)),
            )
        }

        BasicText(
            text = "峰值 ${peak.minutes.coerceAtLeast(0)} 分钟",
            style = TextStyle(color = secondary, fontSize = 12.sp * spec.type.scale),
            modifier = Modifier.align(Alignment.TopStart),
        )
    }
}

private const val MIN_POINTS = 2
private const val CHART_DP = 160
private const val PAD_DP = 12
private const val LINE_DP = 2
private const val PEAK_RADIUS_DP = 4
private const val AREA_TOP_ALPHA = 0.28f
private const val AREA_BOTTOM_ALPHA = 0.02f
