package io.legado.app.core.host.capacweight

/**
 * 双权重排序汇总统计。
 *
 * 用途：从一次排序结果中提取综合分均值、最优与最末瓮件，供方案对比报表使用。
 * 纯函数聚合，不修改原结果，重复调用结果一致。
 */
data class CapacWeightStats(
    val total: Int,
    val topKSize: Int,
    val avgComposite: Double,
    val avgRatioNorm: Double,
    val avgMudNorm: Double,
    val bestId: String,
    val worstId: String
) {
    companion object {
        /** 空结果兜底：全零空对象，禁止返回 null。 */
        val EMPTY = CapacWeightStats(
            total = 0,
            topKSize = 0,
            avgComposite = 0.0,
            avgRatioNorm = 0.0,
            avgMudNorm = 0.0,
            bestId = "",
            worstId = ""
        )
    }
}

/** 排序结果聚合器。 */
class CapacWeightStatsAggregator {

    /**
     * 汇总一次排序结果。
     *
     * 口径：综合分均值按全量 ranked 计算，不只算 TopK；最优取综合分最高者，
     * 最末取综合分最低者；结果为空时返回 EMPTY。
     */
    fun summarize(result: CapacWeightResult): CapacWeightStats {
        val ranked = result.ranked
        if (ranked.isEmpty()) return CapacWeightStats.EMPTY

        val avg = ranked.sumOf { it.composite } / ranked.size
        val avgRatio = ranked.sumOf { it.ratioNorm } / ranked.size
        val avgMud = ranked.sumOf { it.mudNorm } / ranked.size
        val best = ranked.maxByOrNull { it.composite }
        val worst = ranked.minByOrNull { it.composite }

        return CapacWeightStats(
            total = ranked.size,
            topKSize = result.topK.size,
            avgComposite = avg,
            avgRatioNorm = avgRatio,
            avgMudNorm = avgMud,
            bestId = best?.id ?: "",
            worstId = worst?.id ?: ""
        )
    }

    /**
     * 汇总两套方案的对照结果。
     *
     * 口径：delta 为正计入省泥受抬举，为负计入均衡受抬举，恰为零记持平；
     * 三档互斥且合计等于总条数，便于核对对照没有漏项。
     */
    fun summarizeCompare(compare: List<SchemeCompare>): SchemeCompareSummary {
        if (compare.isEmpty()) return SchemeCompareSummary.EMPTY
        var mudFavored = 0
        var balancedFavored = 0
        var tie = 0
        for (item in compare) {
            when {
                item.delta > 0.0 -> mudFavored++
                item.delta < 0.0 -> balancedFavored++
                else -> tie++
            }
        }
        return SchemeCompareSummary(
            total = compare.size,
            mudSavingFavored = mudFavored,
            balancedFavored = balancedFavored,
            tie = tie
        )
    }

    /** TopK 平均综合分；TopK 为空时返回 0，避免空批除零。 */
    fun topKAverage(result: CapacWeightResult): Double {
        if (result.topK.isEmpty()) return 0.0
        return result.topK.sumOf { it.composite } / result.topK.size
    }

    /**
     * 校验贡献分解是否自洽：每条两段占比之和应在容差内等于 1。
     * 适用条件：用于单测与质检核对加权分解没有漏项；非法空列表返回 true。
     */
    fun sharesSelfConsistent(result: CapacWeightResult, tolerance: Double = 1e-9): Boolean {
        return result.ranked.all { kotlin.math.abs(it.ratioShare + it.mudShare - 1.0) <= tolerance }
    }
}
