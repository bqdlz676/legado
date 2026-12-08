package io.legado.app.core.host.midnightweight

/**
 * 加权汇总结果；空结果各数值取确定默认值，主导段记 null（枚举可空，非崩溃）。
 */
data class WeightSummary(
    val totalDuration: Int,
    val meanIntensity: Double,
    val dominantSegment: WeightSegment?,
    val maxSharePercent: Double,
    val balanceRatio: Double,
    val hhi: Double,
    val meanScore: Double,
    val balanced: Boolean
)

/**
 * 加权统计 Host：汇总总时长、平均光强、主导段、集中度与均衡度，纯函数。
 */
class SolarWeightStats {

    // 均衡度阈值：HHI（占比平方和折算到 0..1）低于该值视为分布均衡。
    private val balancedThreshold = 0.5

    /**
     * 汇总排序结果：主导段取得分最高者；集中度为最大占比折算到 0..1。
     * HHI 按各段占比（0..1）平方和计算，越接近 1 越集中。
     * 空列表返回默认值，不抛异常。
     */
    fun summarize(ranking: WeightRanking): WeightSummary {
        val list = ranking.contributions
        if (list.isEmpty()) {
            return WeightSummary(0, Double.NaN, null, 0.0, 0.0, 0.0, Double.NaN, true)
        }
        val totalDuration = list.sumOf { it.durationMinutes }
        val meanIntensity = list.map { it.lightIntensity }.average()
        val dominant = list.maxByOrNull { it.rawScore }?.segment
        val maxShare = list.maxOf { it.sharePercent }
        val balance = if (ranking.totalScore > 0.0) maxShare / 100.0 else 0.0
        val shares = list.map { it.sharePercent / 100.0 }
        val hhi = shares.sumOf { it * it }
        val meanScore = list.map { it.rawScore }.average()
        val balanced = hhi <= balancedThreshold
        return WeightSummary(
            totalDuration, meanIntensity, dominant, maxShare, balance,
            hhi, meanScore, balanced
        )
    }

    /**
     * 两套方案得分差：以第一套结果为基准，返回第二套总得分相对差值。
     * 基准得分非正（空窗或全零）时记 0，避免除零。
     */
    fun schemeDelta(first: WeightRanking, second: WeightRanking): Double {
        val base = first.totalScore
        if (base <= 0.0) return 0.0
        return (second.totalScore - base) / base
    }

    /**
     * 方案名次重合度：两套方案 TopK 中共同出现的段数占比。
     * 空窗返回 0.0；用于判断换权重是否改变主导段。
     */
    fun rankOverlap(first: WeightRanking, second: WeightRanking, topK: Int): Double {
        val a = first.topK.take(topK).map { it.segment }.toSet()
        val b = second.topK.take(topK).map { it.segment }.toSet()
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / a.size
    }
}
