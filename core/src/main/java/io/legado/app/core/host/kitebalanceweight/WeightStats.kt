package io.legado.app.core.host.kitebalanceweight

/**
 * 双权重排序结果的汇总统计。
 *
 * 口径：统计总分的均值、最值、榜首编号与方案权重；空批返回确定零值。
 * 占比类汇总只在分母非零时计算，避免除零；不重新打分，只消费 [RankResult]。
 */
data class WeightStats(
    val total: Int,
    val meanScore: Double,
    val maxScore: Double,
    val minScore: Double,
    val topId: String,
    val areaWeight: Double,
    val hourWeight: Double
) {
    companion object {
        /** 空批零值：榜首编号记空串，权重回均衡方案口径。 */
        fun empty(): WeightStats = WeightStats(
            total = 0,
            meanScore = 0.0,
            maxScore = 0.0,
            minScore = 0.0,
            topId = "",
            areaWeight = WeightScheme.BALANCED.areaWeight,
            hourWeight = WeightScheme.BALANCED.hourWeight
        )
    }
}

/**
 * 排序汇总执行层。
 * 与 Host 拆开：Host 负责打分排序，Stats 负责跨条聚合，便于分别单测。
 */
class WeightStatsHost {

    /** 汇总一批排序结果。 */
    fun summarize(result: RankResult): WeightStats {
        if (result.entries.isEmpty()) return WeightStats.empty()

        val scores = result.entries.map { it.breakdown.score }
        val mean = scores.sum() / scores.size
        val top = result.entries.firstOrNull()?.record?.id ?: ""
        return WeightStats(
            total = result.total,
            meanScore = mean,
            maxScore = scores.maxOrNull() ?: 0.0,
            minScore = scores.minOrNull() ?: 0.0,
            topId = top,
            areaWeight = result.scheme.areaWeight,
            hourWeight = result.scheme.hourWeight
        )
    }

    /** 总分合计。 */
    fun totalScore(result: RankResult): Double {
        return result.entries.sumOf { it.breakdown.score }
    }

    /** 平均总分；空批回 0。 */
    fun meanScore(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return totalScore(result) / result.entries.size
    }

    /** 最高总分；空批回 0。 */
    fun maxScore(result: RankResult): Double {
        return result.entries.maxOfOrNull { it.breakdown.score } ?: 0.0
    }

    /** 最低总分；空批回 0。 */
    fun minScore(result: RankResult): Double {
        return result.entries.minOfOrNull { it.breakdown.score } ?: 0.0
    }

    /** 榜首编号；空批回空串。 */
    fun topId(result: RankResult): String {
        return result.entries.firstOrNull()?.record?.id ?: ""
    }

    /**
     * 面积段贡献合计：批内所有条目面积段得分之和。
     * 用于对照两套方案下面积指标对总分的整体拉动。
     */
    fun totalAreaContrib(result: RankResult): Double {
        return result.entries.sumOf { it.breakdown.areaContrib }
    }

    /** 工时段贡献合计。 */
    fun totalHourContrib(result: RankResult): Double {
        return result.entries.sumOf { it.breakdown.hourContrib }
    }

    /**
     * 批内平均面积段占比（0–1）；无得分条目回 0。
     * 占比是逐条口径，这里再跨条平均，反映面积指标在打分中的平均话语权。
     */
    fun meanAreaShare(result: RankResult): Double {
        val scored = result.entries.filter { it.breakdown.score > 0.0 }
        if (scored.isEmpty()) return 0.0
        return scored.sumOf { it.breakdown.areaShare } / scored.size
    }

    /** 批内平均工时段占比（0–1）；无得分条目回 0。 */
    fun meanHourShare(result: RankResult): Double {
        val scored = result.entries.filter { it.breakdown.score > 0.0 }
        if (scored.isEmpty()) return 0.0
        return scored.sumOf { it.breakdown.hourShare } / scored.size
    }

    /** TopK 条数回显；空批回 0。 */
    fun topKSize(result: RankResult): Int {
        return result.topK.size
    }

    /** 得分极差：最高减最低；空批回 0。极差大说明批内水平分化明显。 */
    fun scoreSpread(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return maxScore(result) - minScore(result)
    }

    /** 上榜编号清单：按名次给出，供结果回查。 */
    fun topKIds(result: RankResult): List<String> = result.topK.map { it.record.id }

    /** 有得分条目数：总分大于 0 的条目；全零批回 0。 */
    fun scoredCount(result: RankResult): Int {
        return result.entries.count { it.breakdown.score > 0.0 }
    }

    /** 面积段与工时段贡献合计之比；工时段为 0 时回 0，避免除零。 */
    fun contribBalance(result: RankResult): Double {
        val hour = totalHourContrib(result)
        if (hour <= 0.0) return 0.0
        return totalAreaContrib(result) / hour
    }

    /** 方案标签回显；与权重字段一起写进注记。 */
    fun schemeLabel(result: RankResult): String = result.scheme.label

    /** 最低分条目编号；空批回空串。 */
    fun bottomId(result: RankResult): String {
        return result.entries.lastOrNull()?.record?.id ?: ""
    }

    /** 得分中位数：条目按总分排序后取中间值；偶数条取中间两值平均。 */
    fun medianScore(result: RankResult): Double {
        val scores = result.entries.map { it.breakdown.score }.sorted()
        if (scores.isEmpty()) return 0.0
        val mid = scores.size / 2
        return if (scores.size % 2 == 1) scores[mid] else (scores[mid - 1] + scores[mid]) / 2.0
    }

    /** 平均面积归一值；空批回 0，对照面积指标在批内的整体水平。 */
    fun meanAreaNorm(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.breakdown.areaNorm } / result.entries.size
    }

    /** 平均工时归一值；空批回 0。 */
    fun meanHourNorm(result: RankResult): Double {
        if (result.entries.isEmpty()) return 0.0
        return result.entries.sumOf { it.breakdown.hourNorm } / result.entries.size
    }

    /** 前列三条编号；不足三条按实际条数返回。 */
    fun topThreeIds(result: RankResult): List<String> = topKIds(result).take(3)

    /** 方案权重对回显：面积权重到工时权重，供注记层核对当前打分口径。 */
    fun weightPair(result: RankResult): Pair<Double, Double> =
        result.scheme.areaWeight to result.scheme.hourWeight
}
