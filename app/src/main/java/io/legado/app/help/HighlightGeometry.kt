package io.legado.app.help

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin
import kotlin.math.sqrt

object HighlightGeometry {

    const val GLYPH_BOX_CENTER_RATIO = 0.37f

    /** 填色带上下边界并列；渲染只取 top/bottom，不必再回传基线与字高。 */
    data class Band(val top: Float, val bottom: Float)

    /**
     * Minimum ink-to-edge distance that retains the requested horizontal cap radius.
     * 为什么按椭圆墨盒反推余量：端帽要包住字形，可用边距不足时先算清所需最小间距，避免圆帽压到边框。
     */
    fun pillClearance(radius: Float, inkTop: Float, inkBottom: Float,
        top: Float, bottom: Float, border: Float): Float {
        val radiusY = (bottom - top) / 2f - border
        if (radiusY <= 0f) return maxOf(radius, border + 0.01f)
        val centerY = (top + bottom) / 2f
        val vertical = maxOf(kotlin.math.abs(inkTop - centerY), kotlin.math.abs(inkBottom - centerY))
            .div(radiusY).coerceIn(0f, 1f)
        return border + (radius - border).coerceAtLeast(0f) * (1f - sqrt(1f - vertical * vertical)) + 0.01f
    }

    /**
     * Largest horizontal end radius whose inner ellipse still contains this glyph's ink box.
     * 为什么余量不足就收窄水平半径：椭圆内沿要包住墨盒，硬留圆帽会撞进边框，故余量够才给所求半径。
     */
    fun pillRadiusX(
        desired: Float,
        clearance: Float,
        inkTop: Float,
        inkBottom: Float,
        top: Float,
        bottom: Float,
        border: Float
    ): Float {
        // An icon touching the ink leaves no room for both a border and a curved cap.
        if (clearance <= border) return 0f
        val radiusY = (bottom - top) / 2f - border
        if (radiusY <= 0f) return 0f
        val centerY = (top + bottom) / 2f
        val vertical = maxOf(kotlin.math.abs(inkTop - centerY), kotlin.math.abs(inkBottom - centerY))
            .div(radiusY).coerceIn(0f, 1f)
        val intrusion = 1f - sqrt(1f - vertical * vertical)
        if (intrusion == 0f) return desired
        return minOf(desired, border + (clearance - border) / intrusion).coerceAtLeast(0f)
    }

    /**
     * 按填充形状落填色带；各形状依字体度量算上下界，再夹到行高范围内。
     * 为什么先算后夹：填色跑出文字行会压到上下行，夹到 [0, height] 内保证色带只占本行。
     */
    fun fillBand(
        baseline: Float,
        textSize: Float,
        height: Float,
        shape: HighlightStyle.FillShape,
        dp: Float
    ): Band {
        val (top, bottom) = when (shape) {
            HighlightStyle.FillShape.RECTANGLE -> 0f to height
            HighlightStyle.FillShape.HALF -> {
                baseline - textSize * 0.5f to baseline + 2f * dp
            }

            HighlightStyle.FillShape.BASELINE -> {
                baseline + dp to baseline + 5f * dp
            }

            else -> {
                baseline - textSize * 0.9f - 2f * dp to
                    baseline + textSize * 0.16f + 2f * dp
            }
        }
        val clampedTop = top.coerceIn(0f, height)
        return Band(clampedTop, bottom.coerceIn(clampedTop, height))
    }

    /** 删除线纵坐标：取升部与降部的视觉中点，而不是贴基线，保证划线压在字身中间。 */
    fun strikeY(baseline: Float, ascent: Float, descent: Float): Float {
        return baseline + (ascent + descent) / 2f
    }

    /**
     * 下划线渲染底边；双线/波浪按线型加额外 extent。
     * 为什么分型加宽：双线与波浪视觉上比单线更厚，底缘随线型下移，避免粗线压到下一行字。
     */
    fun underlineRenderBottom(
        baseline: Float,
        distancePx: Float,
        strokeWidthPx: Float,
        kind: HighlightStyle.Kind
    ): Float {
        val width = strokeWidthPx.coerceAtLeast(0f)
        val distance = distancePx.coerceAtLeast(0f)
        val extent = when (kind) {
            HighlightStyle.Kind.DOUBLE -> width + 1f
            HighlightStyle.Kind.WAVY -> width * 1.5f
            else -> width / 2f
        }
        return baseline + distance + extent
    }

    /** 字形上界：基线加升部，再夹在行高内；避免上行笔画被行框裁掉。 */
    fun glyphTop(baseline: Float, ascent: Float, height: Float): Float {
        return (baseline + ascent).coerceIn(0f, height)
    }

    /** 字形下界：基线加降部，再夹在行高内；避免下行笔画（如钩、捺）被行框裁掉。 */
    fun glyphBottom(baseline: Float, descent: Float, height: Float): Float {
        return (baseline + descent).coerceIn(0f, height)
    }

    /**
     * 波浪线采样点：按波长取正弦，等步长取点；非法区间/步长/波长返回空数组。
     * 为什么先判非法：除零与负步长会造成死循环或 NaN，提前回空避免渲染链路拿到坏点。
     */
    fun wavePoints(
        x0: Float,
        x1: Float,
        baseY: Float,
        amplitude: Float,
        wavelength: Float,
        step: Float
    ): FloatArray {
        if (x1 <= x0 || step <= 0f || wavelength <= 0f) return FloatArray(0)
        val segments = ceil((x1 - x0) / step).toInt()
        val points = FloatArray((segments + 1) * 2)
        for (index in 0..segments) {
            val x = if (index == segments) x1 else x0 + index * step
            val phase = (x - x0) / wavelength * (2.0 * PI)
            points[index * 2] = x
            points[index * 2 + 1] = (baseY + amplitude * sin(phase)).toFloat()
        }
        return points
    }

}
