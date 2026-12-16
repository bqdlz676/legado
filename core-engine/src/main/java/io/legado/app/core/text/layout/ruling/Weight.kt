package io.legado.app.core.text.layout.ruling

import kotlin.math.roundToInt

/**
 * 界线线宽与墨色阶：半像素取整、亚像素托底、墨色阶脏值回落。
 *
 * 〔取整口径〕厚度非整像素时归到最近半像素格，标 halfPixel；归整后线宽低于 1px 钳到 1px，
 * 标 minWidth——亚像素线在多数屏上会断，不托底就看不见。
 * 〔墨色口径〕inkLevel∈[0,1]，越接近纸色越淡；≤0 判 invalid 归 0.5，不抛不崩。
 * 〔分工〕列距上的线粗上限归 GridSpec，本件只做像素网格与墨色阶归一；[colPitchPx] 为
 * 预留口径位，供后续按列距逐线微调线宽，当前不参与计算。
 */
class Weight {

    /** 一次线宽 / 墨色阶归一结果。 */
    data class WeightResult(
        val lineWidthPx: Double,
        val inkLevel: Double,
        val invalid: Boolean,
        val halfPixel: Boolean,
        val minWidth: Boolean,
    )

    /** 归一一条界线的线宽与墨色阶。 */
    fun weight(thicknessPx: Double, colPitchPx: Double, inkLevel: Double): WeightResult {
        val invalid = inkLevel <= 0.0
        val level = if (invalid) DEFAULT_INK_LEVEL else inkLevel
        val snapped = roundToHalf(thicknessPx)
        val halfPixel = snapped != thicknessPx
        val minWidth = snapped < MIN_LINE_WIDTH_PX
        val lineWidth = if (minWidth) MIN_LINE_WIDTH_PX else snapped
        return WeightResult(lineWidth, level, invalid, halfPixel, minWidth)
    }

    companion object {
        /** 墨色阶脏值回落档：中性偏淡，不抢正文。 */
        const val DEFAULT_INK_LEVEL: Double = 0.5

        /** 线宽托底：1px 是屏幕不断线的最低线宽。 */
        const val MIN_LINE_WIDTH_PX: Double = 1.0

        /** 归到最近半像素格：乘二取整再除二。 */
        private fun roundToHalf(value: Double): Double =
            (value * 2.0).roundToInt() / 2.0
    }
}
