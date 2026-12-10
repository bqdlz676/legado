package io.legado.app.core.host.kojiweight

/**
 * 双权重排序累计统计：上榜条数、两套方案各自条数、总分/出品段/陈酿段均值、无效记录数。
 * 为什么用 data class：统计件不手写 copy/equals/hashCode，由编译器生成，避免哈希口径漂移。
 */
data class KojiWeightStats(
    val rankedCount: Int,
    val balancedCount: Int,
    val yieldFirstCount: Int,
    val avgScore: Double,
    val avgYieldSegment: Double,
    val avgAgingSegment: Double,
    val invalidCount: Int
) {

    /** 快照：统计对象即不可变状态，snapshot 原样返回供上层留档。 */
    fun snapshot(): KojiWeightStats = this

    /**
     * 累计一次排序结果，返回新统计对象。
     * 为什么方案条数按全量清单计：TopK 只是视图，统计口径落在参与排序的全部批次上。
     * 为什么两段均值单列：可以看出榜单整体偏出品驱动还是偏陈酿驱动，不必回扫明细。
     */
    fun apply(result: WeightResult): KojiWeightStats {
        val n = result.all.size
        val nextRanked = rankedCount + n
        val nextBalanced = balancedCount + if (result.scheme == WeightScheme.BALANCED) n else 0
        val nextYieldFirst = yieldFirstCount + if (result.scheme == WeightScheme.YIELD_FIRST) n else 0
        val scoreSum = result.all.sumOf { it.totalScore }
        val yieldSum = result.all.sumOf { it.yieldSegment }
        val agingSum = result.all.sumOf { it.agingSegment }
        val nextAvgScore = weighted(avgScore, rankedCount, scoreSum, nextRanked)
        val nextAvgYield = weighted(avgYieldSegment, rankedCount, yieldSum, nextRanked)
        val nextAvgAging = weighted(avgAgingSegment, rankedCount, agingSum, nextRanked)
        return KojiWeightStats(
            rankedCount = nextRanked,
            balancedCount = nextBalanced,
            yieldFirstCount = nextYieldFirst,
            avgScore = nextAvgScore,
            avgYieldSegment = nextAvgYield,
            avgAgingSegment = nextAvgAging,
            invalidCount = invalidCount + result.invalidCount
        )
    }

    /** 增量均值：首条直接取本批均值，此后按条数加权摊薄，避免重复求和累积浮点误差。 */
    private fun weighted(prevAvg: Double, prevCount: Int, batchSum: Double, nextCount: Int): Double {
        if (nextCount == 0) {
            return 0.0
        }
        return (prevAvg * prevCount + batchSum) / nextCount
    }

    companion object {
        /** 空态统计：尚未累计任何排序，七字段均为零值。 */
        val Empty = KojiWeightStats(0, 0, 0, 0.0, 0.0, 0.0, 0)
    }
}
