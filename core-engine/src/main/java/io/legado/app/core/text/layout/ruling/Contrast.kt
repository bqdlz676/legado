package io.legado.app.core.text.layout.ruling

import kotlin.math.abs

/**
 * 界线与纸色明度差复核：越界钳回、过淡检出、过浓给压暗建议。
 *
 * 〔钳制口径〕任一明度越出 [0,1] 判 invalid 并钳回边界，标 clamped；样本不丢弃。
 * 〔可辨口径〕明度差低于下限标 faded——淡到看不见等于没画；高于上限标 dominant——
 * 界线比正文抢眼，并给压到上限的建议明度值。
 */
class Contrast(
    /** 可辨下限：差小于此视为界线消失。 */
    private val minDiff: Double = MIN_DIFF,
    /** 抢眼上限：差大于此压界线向纸色靠。 */
    private val maxDiff: Double = MAX_DIFF,
) {

    /** 一次明度差复核结果。 */
    data class ContrastResult(
        val lineLuma: Double,
        val paperLuma: Double,
        val diff: Double,
        val invalid: Boolean,
        val clamped: Boolean,
        val faded: Boolean,
        val dominant: Boolean,
        /** dominant 时压到上限的建议线明度；其余为 null。 */
        val suggestedLineLuma: Double?,
    )

    /** 复核线 / 纸明度差；越界钳回，不抛。 */
    fun contrast(lineLuma: Double, paperLuma: Double): ContrastResult {
        val outOfRange = lineLuma !in 0.0..1.0 || paperLuma !in 0.0..1.0
        val clampedLine = lineLuma.coerceIn(0.0, 1.0)
        val clampedPaper = paperLuma.coerceIn(0.0, 1.0)
        val diff = abs(clampedLine - clampedPaper)
        val faded = diff < minDiff
        val dominant = diff > maxDiff
        val suggested = if (dominant) suggestLineLuma(clampedLine, clampedPaper) else null
        return ContrastResult(
            lineLuma = clampedLine,
            paperLuma = clampedPaper,
            diff = diff,
            invalid = outOfRange,
            clamped = outOfRange,
            faded = faded,
            dominant = dominant,
            suggestedLineLuma = suggested,
        )
    }

    /** 把线明度推到与纸色差恰为上限：同侧推进，再钳回 [0,1]。 */
    private fun suggestLineLuma(line: Double, paper: Double): Double {
        val towardLine = if (line >= paper) 1.0 else -1.0
        return (paper + towardLine * maxDiff).coerceIn(0.0, 1.0)
    }

    companion object {
        /** 可辨下限默认值：差 0.02 以下肉眼近于无。 */
        const val MIN_DIFF: Double = 0.02

        /** 抢眼上限默认值：差 0.35 以上界线压过正文。 */
        const val MAX_DIFF: Double = 0.35
    }
}
