package io.legado.app.core.host.tuftstep

import io.legado.app.core.host.tuftstep.TuftStepCode.ERR_OK
import io.legado.app.core.host.tuftstep.TuftStepTier.Companion.byTier

/**
 * Stats：批量统计五阶分布。
 * 纯函数、幂等；错误条只计入 errorCount，不进各阶计数与占比。
 */
class TuftStepStats {

    /**
     * 汇总入口：逐条落阶后按阶位归集。
     * counts 顺序固定为疏绒、中绒、密绒、满绒、堆绒，下标 0..4 对应阶位 1..5。
     * percentages 为各阶占有效样本比例；无有效样本时占比全零，不做除零。
     * 空列表返回全零分布，主阶为 0，不抛异常。
     */
    fun summarize(inputs: List<TuftStepInput>): TuftStepDistribution {
        if (inputs.isEmpty()) {
            return emptyDistribution()
        }

        val host = TuftStepHost()
        val counts = MutableList(5) { 0 }
        var errorCount = 0
        var validCount = 0
        var adjacentCount = 0
        var marginSum = 0.0

        for (input in inputs) {
            val result = host.classify(input)
            if (result.errorCode != ERR_OK) {
                errorCount++
                continue
            }
            validCount++
            // 阶位号 1..5 映射到下标 0..4；越界阶位号不计数，保证数组不越界。
            val index = result.tier - 1
            if (index in 0..4) {
                counts[index]++
            }
            marginSum += result.marginToUpper
            if (host.isAdjacentToBoundary(input.heightMm)) {
                adjacentCount++
            }
        }

        val percentages = percentages(counts, validCount)
        val dominant = dominantTier(counts)
        val runnerUp = runnerUpTier(counts, dominant)
        val dominantLabel = host.describeTier(dominant)
        // 临界占比：临界条数除以有效条数；有效条数为零时返回 0，不除零。
        val adjacentRatio = if (validCount == 0) 0.0 else adjacentCount.toDouble() / validCount
        // 平均距上界余量：余量和除以有效条数；有效条数为零时返回 0。
        val meanMargin = if (validCount == 0) 0.0 else marginSum / validCount
        // 有效占比：有效条数除以总条数；总条数非零（空态已提前返回），此处不除零。
        val validRatio = if (inputs.isEmpty()) 0.0 else validCount.toDouble() / inputs.size
        return TuftStepDistribution(
            validCount = validCount,
            errorCount = errorCount,
            counts = counts,
            percentages = percentages,
            dominantTier = dominant,
            dominantLabel = dominantLabel,
            runnerUpTier = runnerUp,
            adjacentCount = adjacentCount,
            adjacentRatio = adjacentRatio,
            meanMarginToUpper = meanMargin,
            validRatio = validRatio
        )
    }

    /**
     * 各阶占比：计数除以有效条数。
     * 有效条数为零时整列返回 0，避免除零；占比和在有效样本下为 1。
     */
    private fun percentages(counts: List<Int>, validCount: Int): List<Double> {
        if (validCount == 0) return counts.map { 0.0 }
        return counts.map { it.toDouble() / validCount }
    }

    /**
     * 主阶判定：取计数最大的阶位。
     * 平票时按阶位号较小者胜出（偏保守，与边界归低阶的口径一致）；
     * 全零时返回 0，表示无主阶。
     */
    private fun dominantTier(counts: List<Int>): Int {
        var bestIndex = -1
        var bestCount = 0
        for (i in counts.indices) {
            if (counts[i] > bestCount) {
                bestCount = counts[i]
                bestIndex = i
            }
        }
        if (bestIndex < 0) return 0
        return byTier(bestIndex + 1)?.tier ?: 0
    }

    /**
     * 次阶判定：剔除主阶后取计数最高者；平票仍取阶位号较小者。
     * 无有效样本或仅剩一阶时返回 0。
     */
    private fun runnerUpTier(counts: List<Int>, dominant: Int): Int {
        var bestIndex = -1
        var bestCount = 0
        for (i in counts.indices) {
            if (i + 1 == dominant) continue
            if (counts[i] > bestCount) {
                bestCount = counts[i]
                bestIndex = i
            }
        }
        if (bestIndex < 0 || bestCount == 0) return 0
        return byTier(bestIndex + 1)?.tier ?: 0
    }

    /** 空态兜底：计数、占比、主阶、临界数全部为零。 */
    private fun emptyDistribution(): TuftStepDistribution {
        return TuftStepDistribution(
            validCount = 0,
            errorCount = 0,
            counts = listOf(0, 0, 0, 0, 0),
            percentages = listOf(0.0, 0.0, 0.0, 0.0, 0.0),
            dominantTier = 0,
            dominantLabel = "无有效绒高",
            runnerUpTier = 0,
            adjacentCount = 0,
            adjacentRatio = 0.0,
            meanMarginToUpper = 0.0,
            validRatio = 0.0
        )
    }
}
