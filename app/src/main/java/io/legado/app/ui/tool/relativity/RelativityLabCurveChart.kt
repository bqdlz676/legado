package io.legado.app.ui.tool.relativity

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion

/**
 * 实验室双曲线自绘画布：狭义（朱砂）/ 广义（暖金）两条扫描曲线 + 临界点呼吸光晕 + 当前高度标记。
 *
 * 口径：曲线点全部来自 [RelativityLabSnapshot.points]（lab.json 96 点扫描），本画布不重算数值；
 * 横轴高度 [minAltitudeKm..maxAltitudeKm]，纵轴量程取两列扫描值的实测 min/max，不外推。
 * 颜色只取 [ComponentTokens]：朱砂 [ComponentTokens.textAccent] 表狭义变慢，
 * 暖金 [ComponentTokens.brandGold] 表广义变快；辉光用 [ComponentTokens.colorGlow]，
 * 全程实色 + 透明度，不使用线性渐变。
 */
@Composable
fun RelativityLabCurveChart(
    data: RelativityLabSnapshot,
    altitudeKm: Double,
    modifier: Modifier = Modifier,
) {
    // 临界点呼吸：1800ms 慢入慢出循环（InkMotion 辉光档），透明度 / 半径同周期起伏。
    val breath = rememberInfiniteTransition(label = "labCriticalBreath")
    val breathFactor by breath.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = InkMotion.glowBreathTween(),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "labCriticalBreathFactor",
    )

    val points = data.points
    val yMin = minOf(points.minOf { it.srUsPerDay }, points.minOf { it.grUsPerDay })
    val yMax = maxOf(points.maxOf { it.srUsPerDay }, points.maxOf { it.grUsPerDay })
    val xMin = data.altitudeMinKm
    val xMax = data.altitudeMaxKm
    val critical = data.criticalAltitudeKm

    val srColor = ComponentTokens.textAccent
    val grColor = ComponentTokens.brandGold
    val glowColor = ComponentTokens.colorGlow

    Canvas(modifier = modifier.fillMaxWidth().height(220.dp)) {
        val width = size.width
        val height = size.height
        val padLeft = 52f
        val padRight = 16f
        val padTop = 18f
        val padBottom = 26f
        val plotW = width - padLeft - padRight
        val plotH = height - padTop - padBottom

        fun xOf(altitude: Double): Float {
            if (xMax <= xMin) return padLeft
            return padLeft + ((altitude - xMin) / (xMax - xMin)).toFloat() * plotW
        }

        fun yOf(value: Double): Float {
            val span = (yMax - yMin).takeIf { it > 1e-9 } ?: 1.0
            return padTop + (1f - ((value - yMin) / span).toFloat()) * plotH
        }

        // 零值基线（狭义 / 广义相抵处的横轴参考线）。
        val zeroY = yOf(0.0)
        drawLine(
            color = ComponentTokens.colorDivider,
            start = Offset(padLeft, zeroY),
            end = Offset(width - padRight, zeroY),
            strokeWidth = 1f,
        )

        // 广义曲线（暖金）。
        drawSeries(points.map { Offset(xOf(it.altitudeKm), yOf(it.grUsPerDay)) }, grColor)
        // 狭义曲线（朱砂）。
        drawSeries(points.map { Offset(xOf(it.altitudeKm), yOf(it.srUsPerDay)) }, srColor)

        // 临界点：垂直定位线 + 双层呼吸光晕；位置回源 lab.json criticalPoint.altitudeKm。
        if (critical.isFinite() && critical in xMin..xMax) {
            val cx = xOf(critical)
            drawLine(
                color = glowColor.copy(alpha = 0.55f),
                start = Offset(cx, padTop),
                end = Offset(cx, padTop + plotH),
                strokeWidth = 1.5f,
            )
            val haloRadius = (10f + 10f * breathFactor)
            drawCircle(
                color = glowColor.copy(alpha = 0.22f + 0.30f * breathFactor),
                radius = haloRadius * 1.8f,
                center = Offset(cx, zeroY),
            )
            drawCircle(
                color = glowColor.copy(alpha = 0.55f + 0.35f * breathFactor),
                radius = haloRadius,
                center = Offset(cx, zeroY),
            )
        }

        // 当前高度：竖向指示线 + 双曲线上各一枚落点。
        val currentX = xOf(altitudeKm.coerceIn(xMin, xMax))
        drawLine(
            color = ComponentTokens.textSecondary.copy(alpha = 0.45f),
            start = Offset(currentX, padTop),
            end = Offset(currentX, padTop + plotH),
            strokeWidth = 1f,
        )
        val currentSr = data.curve.srAt(altitudeKm)
        val currentGr = data.curve.grAt(altitudeKm)
        drawCircle(color = srColor, radius = 5f, center = Offset(currentX, yOf(currentSr)))
        drawCircle(color = grColor, radius = 5f, center = Offset(currentX, yOf(currentGr)))

        // 纵轴刻度：上下两端各标一档（实色文字由平台图层绘制，此处只留刻度线位）。
        drawLine(
            color = ComponentTokens.colorDivider,
            start = Offset(padLeft, padTop),
            end = Offset(padLeft + 4f, padTop),
            strokeWidth = 1f,
        )
        drawLine(
            color = ComponentTokens.colorDivider,
            start = Offset(padLeft, padTop + plotH),
            end = Offset(padLeft + 4f, padTop + plotH),
            strokeWidth = 1f,
        )
    }
}

/** 画一条折线序列；相邻点连线，不做平滑补线。 */
private fun DrawScope.drawSeries(
    series: List<Offset>,
    color: Color,
) {
    if (series.size < 2) return
    val path = Path().apply {
        moveTo(series.first().x, series.first().y)
        series.drop(1).forEach { lineTo(it.x, it.y) }
    }
    // drawPath 没有 strokeWidth 形参（那是 drawLine 的口径），线宽必须走 Stroke 样式，否则 K2 直接报候选不匹配。
    drawPath(path, color = color, style = Stroke(width = 2f))
}
