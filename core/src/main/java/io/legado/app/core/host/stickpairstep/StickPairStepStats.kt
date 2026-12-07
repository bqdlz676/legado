package io.legado.app.core.host.stickpairstep

import kotlin.math.sqrt

/**
 * 配双分阶批量汇总（Stats 层）。
 *
 * 职责：统计五阶各自件数、差值均值与离散度、错误件数、临界件数。
 * 边界：空列表返回全零确定对象；错误件不计入差值统计，避免 NaN 污染汇总。
 */

/** 分阶汇总结果。counts 下标 1..5 对齐工序阶。 */
data class StickPairStepSummary(
    val counts: List<Int>,
    val invalidCount: Int,
    val validCount: Int,
    val avgDeltaMm: Double,
    val deltaStdDevMm: Double,
    val deltaSpreadMm: Double,
    /** 件数最多的阶号；无有效件为 0。 */
    val dominantStage: Int,
    /** 件数最多一阶的件数。 */
    val maxStageCount: Int,
    /** 恰落在分界值上的件数。 */
    val boundaryHits: Int,
    /** 错误件占比，落在 [0,1]。 */
    val invalidShare: Double,
    /** 五阶区间跨度均值，供工艺口径对照。 */
    val avgBandSpanMm: Double,
    /** 各阶件数占有效件比例，下标 1..5。 */
    val distribution: List<Double>
)

object StickPairStepStats {

    /**
     * 汇总一批分阶结果。
     * 为什么错误件单列：错误件差值不可信，计入均值会把平均差值拉偏；
     * 单列后工序看板可先看良率再看分布。
     * 幂等：只读列表，不修改元素。
     */
    fun summarize(results: List<StickPairStepResult>): StickPairStepSummary {
        val valid = results.filter { it.code == StepCode.OK }
        val invalid = results.size - valid.size
        val counts = MutableList(6) { 0 }

        for (r in valid) {
            if (StickPairStepModel.isValidStage(r.stageIndex)) {
                counts[r.stageIndex] += 1
            }
        }

        val avg = if (valid.isEmpty()) {
            0.0
        } else {
            valid.sumOf { it.deltaMm } / valid.size
        }

        val stdDev = if (valid.isEmpty()) {
            0.0
        } else {
            val variance = valid.sumOf { (it.deltaMm - avg).pow2() } / valid.size
            sqrt(variance.coerceAtLeast(0.0))
        }

        val spread = if (valid.isEmpty()) {
            0.0
        } else {
            valid.maxOf { it.deltaMm } - valid.minOf { it.deltaMm }
        }

        val dominant = counts.indices.filter { it > 0 }
            .maxByOrNull { counts[it] } ?: 0
        val maxCount = if (dominant == 0) 0 else counts[dominant]
        val boundaryHits = valid.count { it.boundaryHit }

        val invalidShare = if (results.isEmpty()) {
            0.0
        } else {
            invalid.toDouble() / results.size
        }

        val spanSum = (StickPairStepSpec.STAGE_MIN..StickPairStepSpec.STAGE_MAX)
            .sumOf { StickPairStepModel.spanOf(it) }
        val avgSpan = spanSum / StickPairStepSpec.STAGE_MAX

        val dist = if (valid.isEmpty()) {
            MutableList(6) { 0.0 }
        } else {
            counts.map { it.toDouble() / valid.size }
        }

        return StickPairStepSummary(
            counts = counts.toList(),
            invalidCount = invalid,
            validCount = valid.size,
            avgDeltaMm = avg,
            deltaStdDevMm = stdDev,
            deltaSpreadMm = spread,
            dominantStage = dominant,
            maxStageCount = maxCount,
            boundaryHits = boundaryHits,
            invalidShare = invalidShare,
            avgBandSpanMm = avgSpan,
            distribution = dist
        )
    }

    /** 平方扩展：避免在汇总里重复写乘法。 */
    private fun Double.pow2(): Double = this * this

    /**
     * 指定阶的件数；阶号越界返回 0，不抛异常。
     * 适用条件：看板按阶号取数时调用。
     */
    fun countOf(summary: StickPairStepSummary, stageIndex: Int): Int {
        if (!StickPairStepModel.isValidStage(stageIndex)) {
            return 0
        }
        return summary.counts[stageIndex]
    }

    /**
     * 指定阶的占比；无有效件返回 0，不除零。
     */
    fun shareOf(summary: StickPairStepSummary, stageIndex: Int): Double {
        if (summary.validCount == 0) {
            return 0.0
        }
        return countOf(summary, stageIndex).toDouble() / summary.validCount
    }
}
