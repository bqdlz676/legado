package io.legado.app.core.host.rubbingweight

/**
 * 排序结果统计：榜首、分值区间、中位数与可读性贡献占比，用于复盘两套方案的取向差异。
 *
 * 适用条件：对一次 rank 产出的榜单做汇总；空榜返回零值统计，不抛异常。
 */
data class RubbingWeightStats(
    val schemeKey: String,
    val orientation: String,
    val count: Int,
    val top1Id: String,
    val top1Name: String,
    val scoreMin: Double,
    val scoreMax: Double,
    val scoreMedian: Double,
    val avgLegShare: Double,
    val totalLegPart: Double,
    val totalEraPart: Double,
    val belowHalfCount: Int
) {
    companion object {
        /** 低分阈值：总分低于 0.5 视为偏弱碑刻，单独计数供筛选。 */
        const val WEAK_THRESHOLD: Double = 0.5

        /** 空榜零值：榜首字段为空，分值区间为零。 */
        fun empty(schemeKey: String): RubbingWeightStats = RubbingWeightStats(
            schemeKey = schemeKey,
            orientation = "",
            count = 0,
            top1Id = "",
            top1Name = "",
            scoreMin = 0.0,
            scoreMax = 0.0,
            scoreMedian = 0.0,
            avgLegShare = 0.0,
            totalLegPart = 0.0,
            totalEraPart = 0.0,
            belowHalfCount = 0
        )
    }
}

/**
 * 榜单聚合器。
 *
 * 贡献占比只统计总分大于零的条目：零分条目两项贡献都为零，
 * 强行除会产生 0/0，计入均值会把占比口径搅乱。
 */
class RubbingWeightStatsAggregator {

    fun summarize(
        ranked: List<RubbingRanked>,
        scheme: RubbingScheme
    ): RubbingWeightStats {
        if (ranked.isEmpty()) {
            return RubbingWeightStats.empty(scheme.key)
        }

        val top1 = ranked.first()
        val scores = ranked.map { it.totalScore }
        val scored = ranked.filter { it.totalScore > 0.0 }
        val avgLegShare = if (scored.isEmpty()) 0.0 else {
            scored.map { it.legPart / it.totalScore }.average()
        }
        val median = medianOf(scores)
        val totalLeg = ranked.sumOf { it.legPart }
        val totalEra = ranked.sumOf { it.eraPart }
        val belowHalf = ranked.count { it.totalScore < RubbingWeightStats.WEAK_THRESHOLD }

        return RubbingWeightStats(
            schemeKey = scheme.key,
            orientation = scheme.orientation,
            count = ranked.size,
            top1Id = top1.id,
            top1Name = top1.name,
            scoreMin = scores.minOrNull() ?: 0.0,
            scoreMax = scores.maxOrNull() ?: 0.0,
            scoreMedian = median,
            avgLegShare = avgLegShare,
            totalLegPart = totalLeg,
            totalEraPart = totalEra,
            belowHalfCount = belowHalf
        )
    }

    /** 中位数：偶数条取中间两项均值；空列表返回零。 */
    private fun medianOf(scores: List<Double>): Double {
        if (scores.isEmpty()) {
            return 0.0
        }
        val sorted = scores.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }
}
