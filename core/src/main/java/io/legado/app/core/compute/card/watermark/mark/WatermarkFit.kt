package io.legado.app.core.compute.card.watermark.mark

import kotlin.math.ceil

/**
 * 为什么需要它：水印文案长短不一，直接按原始字号摆会溢出可用宽；先按字号 × 字数估宽，
 * 再等比缩到可用宽，同时守住最小字号下限——缩到下限仍放不下就记下 floorHit，交给上层降档，
 * 不允许把字号压成不可读的负数或零。
 */
data class WatermarkFit(
    /** 拟合后字号（px，已守住下限）。 */
    val fontSizePx: Int,
    /** 等比缩放系数（拟合字号 / 原始字号）。 */
    val scale: Float,
    /** 原始字号下的估算宽（px）。 */
    val estimatedWidthPx: Int,
    /** 是否整行放进可用宽（含守下限后恰好放下）。 */
    val fits: Boolean,
    /** 是否触到最小字号下限。 */
    val floorHit: Boolean,
)

object WatermarkFits {

    /** 全角字宽估算系数：中文水印按一字一字号宽保守估，西文偏窄也不超估。 */
    const val CHAR_WIDTH_FACTOR: Float = 1.0f

    /**
     * 文字水印缩宽入口。
     * @param text 待摆文案；空串按零宽处理。
     * @param fontSizePx 原始字号（px，非正当量按 1 兜底）。
     * @param availableWidthPx 可用宽（px，非正当量按 1 兜底）。
     * @param minFontSizePx 字号下限（px，非正当量按 1 兜底）。
     */
    fun fit(
        text: String,
        fontSizePx: Int,
        availableWidthPx: Int,
        minFontSizePx: Int,
    ): WatermarkFit {
        val size = fontSizePx.coerceAtLeast(1)
        val avail = availableWidthPx.coerceAtLeast(1)
        val floor = minFontSizePx.coerceAtLeast(1)
        val glyphCount = text.length
        val estimated = ceil(size * glyphCount * CHAR_WIDTH_FACTOR).toInt().coerceAtLeast(0)
        if (glyphCount == 0) {
            return WatermarkFit(size, 1f, 0, fits = true, floorHit = false)
        }
        if (estimated <= avail) {
            return WatermarkFit(size, 1f, estimated, fits = true, floorHit = false)
        }
        val ratio = avail.toFloat() / estimated.toFloat()
        var fitted = (size * ratio).toInt()
        var floorHit = false
        if (fitted < floor) {
            fitted = floor
            floorHit = true
        }
        val fittedWidth = ceil(fitted * glyphCount * CHAR_WIDTH_FACTOR).toInt()
        return WatermarkFit(
            fontSizePx = fitted,
            scale = fitted.toFloat() / size.toFloat(),
            estimatedWidthPx = estimated,
            fits = fittedWidth <= avail,
            floorHit = floorHit,
        )
    }
}
