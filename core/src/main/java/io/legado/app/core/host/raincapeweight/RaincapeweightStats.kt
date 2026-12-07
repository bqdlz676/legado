package io.legado.app.core.host.raincapeweight

/**
 * 排序结果汇总 Stats：对一榜得分做均值、极值、极差与贡献结构统计。
 * 空榜时所有聚合值退回 0.0；均值只在已得分样本上计算，非法条目不进均值。
 */

/** 汇总产物：样本数、总分均值/最大/最小/极差、两条线平均占比。 */
data class WeightStatsResult(
    val scoredCount: Int,
    val averageTotal: Double,
    val maxTotal: Double,
    val minTotal: Double,
    val spread: Double,
    val averageAreaShare: Double,
    val averageTimeShare: Double
)

class RaincapeweightStats {

    /** 归集：直接消费 [WeightRanking.all]，空榜给全零兜底。 */
    fun summarize(ranking: WeightRanking): WeightStatsResult {
        val scores = ranking.all
        val n = scores.size
        if (n == 0) {
            return WeightStatsResult(
                scoredCount = 0,
                averageTotal = 0.0,
                maxTotal = 0.0,
                minTotal = 0.0,
                spread = 0.0,
                averageAreaShare = 0.0,
                averageTimeShare = 0.0
            )
        }

        val totals = scores.map { it.total }
        val averageTotal = totals.sum() / n
        val maxTotal = totals.maxOrNull() ?: 0.0
        val minTotal = totals.minOrNull() ?: 0.0
        val averageAreaShare = scores.map { it.areaShare }.sum() / n
        val averageTimeShare = scores.map { it.timeShare }.sum() / n

        return WeightStatsResult(
            scoredCount = n,
            averageTotal = averageTotal,
            maxTotal = maxTotal,
            minTotal = minTotal,
            spread = maxTotal - minTotal,
            averageAreaShare = averageAreaShare,
            averageTimeShare = averageTimeShare
        )
    }

    /** 榜首得分：空榜退回 0.0，供卡片直接展示。 */
    fun topScore(ranking: WeightRanking): Double {
        return ranking.topK.firstOrNull()?.total ?: 0.0
    }

    /** 榜首与次席分差：不足两名时退回 0.0，供判断榜首优势是否稳固。 */
    fun topMargin(ranking: WeightRanking): Double {
        if (ranking.all.size < 2) {
            return 0.0
        }
        return ranking.all[0].total - ranking.all[1].total
    }

    /** 总分中位数：偶数样本取中间两值均值，空榜退回 0.0。 */
    fun medianTotal(ranking: WeightRanking): Double {
        val totals = ranking.all.map { it.total }.sorted()
        if (totals.isEmpty()) {
            return 0.0
        }
        val mid = totals.size / 2
        return if (totals.size % 2 == 1) totals[mid] else (totals[mid - 1] + totals[mid]) / 2.0
    }

    /** 平均面积得分：空榜退回 0.0，供比较两批笠品的遮蔽水平。 */
    fun averageAreaScore(ranking: WeightRanking): Double {
        if (ranking.all.isEmpty()) {
            return 0.0
        }
        return ranking.all.map { it.areaScore }.sum() / ranking.all.size
    }

    /** 平均工时得分：口径同面积得分，越高代表做得越快。 */
    fun averageTimeScore(ranking: WeightRanking): Double {
        if (ranking.all.isEmpty()) {
            return 0.0
        }
        return ranking.all.map { it.timeScore }.sum() / ranking.all.size
    }

    /** 达到指定分数线的笠品数：供评奖圈定入围名单，空榜为 0。 */
    fun countAbove(ranking: WeightRanking, threshold: Double): Int {
        return ranking.all.count { it.total >= threshold }
    }

    /** 垫底笠品 id：空榜记空串，供售后返修名单取用。 */
    fun lowestId(ranking: WeightRanking): String {
        return ranking.all.lastOrNull()?.id ?: ""
    }

    /** 得分是否全员过线：最低分不低于给定阈值，阈值默认 0.5 为中性线。 */
    fun allAbove(ranking: WeightRanking, threshold: Double): Boolean {
        if (ranking.all.isEmpty()) {
            return false
        }
        return ranking.all.all { it.total >= threshold }
    }

    /** 贡献结构是否偏向面积线：面积段平均占比过半即视为面积拉动，边界相等归工时线。 */
    fun areaDriven(stats: WeightStatsResult): Boolean {
        return stats.averageAreaShare > 0.5
    }
}
