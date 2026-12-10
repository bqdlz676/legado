package io.legado.app.core.host.eddyweight

/**
 * 排序结果的聚合统计：总分、均分、中位分、榜首份额、TopK 份额、
 * 头名差距、方案配比留痕与集中程度。
 *
 * 为什么留一份方案配比：事后复盘“为什么这条河段排第一”时，
 * 需要同时看到分数和当时用的权重，否则换方案后无法回溯口径。
 */
data class WeightStats(
    val validCount: Int,
    val invalidCount: Int,
    val validRatio: Double,
    val totalScore: Double,
    val meanScore: Double,
    val medianScore: Double,
    val top1Score: Double,
    val top1Share: Double,
    val topKShare: Double,
    val scoreGapTop1Top2: Double,
    val flowWeight: Double,
    val areaWeight: Double,
    val schemeLabel: String,
    val schemeDescription: String,
    val concentrationLabel: String
) {
    companion object {
        /** 空报告零值：所有分数为 0，不返回 null */
        val EMPTY = WeightStats(
            validCount = 0,
            invalidCount = 0,
            validRatio = 0.0,
            totalScore = 0.0,
            meanScore = 0.0,
            medianScore = 0.0,
            top1Score = 0.0,
            top1Share = 0.0,
            topKShare = 0.0,
            scoreGapTop1Top2 = 0.0,
            flowWeight = 0.0,
            areaWeight = 0.0,
            schemeLabel = "",
            schemeDescription = "",
            concentrationLabel = "无样本"
        )
    }
}

/**
 * 权重统计计算器。
 *
 * 口径：
 * - top1Share = 榜首分 / 总分；topKShare = TopK 分之和 / 总分，总分记 0 时份额为 0。
 * - scoreGapTop1Top2 只在至少两条有效河段时计算，否则记 0。
 * - medianScore 取排序分数的中位值：偶数条取中间两值平均。
 * - concentrationLabel 按榜首份额分档：≥0.5 头部集中，≥0.25 中度集中，其余分散。
 */
object WeightStatsCalculator {

    /**
     * 从排序报告聚合统计：分数、份额、中位值与榜首差距都基于已排序的 ranked 复算；
     * 空报告走 EMPTY 零值并回填方案配比，保证复盘时仍能看到当时的权重口径。
     */
    fun from(report: WeightReport): WeightStats {
        if (report.ranked.isEmpty()) {
            return WeightStats.EMPTY.copy(
                invalidCount = report.invalidCount,
                flowWeight = report.scheme.flowWeight,
                areaWeight = report.scheme.areaWeight,
                schemeLabel = report.scheme.label,
                schemeDescription = report.scheme.description()
            )
        }

        val scores = report.ranked.map { it.score }
        val total = scores.sum()
        val mean = total / scores.size
        val median = medianOf(scores)
        val top1 = scores.first()
        val top1Share = if (total > 0.0) top1 / total else 0.0
        val topKTotal = report.topK.sumOf { it.score }
        val topKShare = if (total > 0.0) topKTotal / total else 0.0
        val gap = if (scores.size >= 2) top1 - scores[1] else 0.0
        val allCount = report.validCount + report.invalidCount
        val validRatio = if (allCount == 0) 0.0 else report.validCount.toDouble() / allCount
        val concentrationLabel = when {
            top1Share >= 0.5 -> "头部集中"
            top1Share >= 0.25 -> "中度集中"
            else -> "分散"
        }

        return WeightStats(
            validCount = report.validCount,
            invalidCount = report.invalidCount,
            validRatio = validRatio,
            totalScore = total,
            meanScore = mean,
            medianScore = median,
            top1Score = top1,
            top1Share = top1Share,
            topKShare = topKShare,
            scoreGapTop1Top2 = gap,
            flowWeight = report.scheme.flowWeight,
            areaWeight = report.scheme.areaWeight,
            schemeLabel = report.scheme.label,
            schemeDescription = report.scheme.description(),
            concentrationLabel = concentrationLabel
        )
    }

    /** 中位值计算：入参已按排序顺序给出，偶数条取中间两项平均 */
    private fun medianOf(scores: List<Double>): Double {
        val n = scores.size
        if (n == 0) return 0.0
        val mid = n / 2
        return if (n % 2 == 1) {
            scores[mid]
        } else {
            (scores[mid - 1] + scores[mid]) / 2.0
        }
    }
}
