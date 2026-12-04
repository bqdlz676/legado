package io.legado.app.core.a2.fontuse2

/**
 * 字宽估算结果。
 *
 * @param widthPx 估算字宽（px）；invalid 时按比例 1.0 回落
 * @param invalid true＝比例或字号非法，结果是回落值，不可信
 */
data class WidthEstimate(val widthPx: Double, val invalid: Boolean)

/**
 * 行高估算结果。
 *
 * @param heightPx 估算行高（px）
 * @param invalid true＝行高比例或字号非法，结果走默认行高比例
 */
data class LineHeightEstimate(val heightPx: Double, val invalid: Boolean)

/**
 * 字宽与行高估算：窄体/宽体比例落字宽，行高比例落行高。
 *
 * 为什么比例 ≤0 直接判 invalid 取 1：负比例会把字宽算成负值，排版回写时整行宽度倒挂；
 * 0 比例等于隐形字，同样不可信。这类输入不参与均值画像，由调用方回灌真实测量值。
 */
object Metrics {

    /** 窄体比例下限：低于此值按窄体对待；宽体比例上限：高于此值按宽体对待。 */
    const val NARROW_BAND = 0.85
    const val WIDE_BAND = 1.15

    /** 非法比例回落取值：比例 1.0 即字号本身宽，不缩不放。 */
    const val DEFAULT_RATIO = 1.0

    /** 非法行高比例回落取值：1.2 倍字号是正文通行行高。 */
    const val DEFAULT_LINE_RATIO = 1.2

    /** 估算单字宽：字号 × 字形比例；比例 ≤0 或字号非法判 invalid，比例取 1.0。 */
    fun width(fontSizePx: Double, glyphRatio: Double): WidthEstimate {
        val sizeValid = fontSizePx.isFinite() && fontSizePx > 0.0
        val ratioValid = glyphRatio.isFinite() && glyphRatio > 0.0
        val invalid = !sizeValid || !ratioValid
        val ratio = if (ratioValid) glyphRatio else DEFAULT_RATIO
        val size = if (sizeValid) fontSizePx else 0.0
        return WidthEstimate(size * ratio, invalid)
    }

    /** 估算行高：字号 × 行高比例；比例 ≤0 或字号非法判 invalid，行高比例取默认 1.2。 */
    fun lineHeight(fontSizePx: Double, lineRatio: Double): LineHeightEstimate {
        val sizeValid = fontSizePx.isFinite() && fontSizePx > 0.0
        val ratioValid = lineRatio.isFinite() && lineRatio > 0.0
        val invalid = !sizeValid || !ratioValid
        val ratio = if (ratioValid) lineRatio else DEFAULT_LINE_RATIO
        val size = if (sizeValid) fontSizePx else 0.0
        return LineHeightEstimate(size * ratio, invalid)
    }

    /** 比例分带：窄体 / 常规 / 宽体；非法比例不归带，交上层判 invalid。 */
    fun band(ratio: Double): RatioBand = when {
        !ratio.isFinite() || ratio <= 0.0 -> RatioBand.INVALID
        ratio < NARROW_BAND -> RatioBand.NARROW
        ratio > WIDE_BAND -> RatioBand.WIDE
        else -> RatioBand.NORMAL
    }
}

/** 字形比例分带；INVALID 只在比例非法时出现，与估算结果的 invalid 口径对齐。 */
enum class RatioBand { NARROW, NORMAL, WIDE, INVALID }
