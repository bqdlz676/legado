package io.legado.app.core.host.pitchpipeweight

/**
 * 打分批次汇总结果（Stats 层）。
 * 贡献分解的两侧求和与总分均值都在此固定口径，避免各调用方各算一遍。
 */
data class PitchpipeWeightStats(
    val total: Int,
    val meanScore: Double,
    val sumCountContribution: Double,
    val sumSpanContribution: Double,
    val topItemId: String,
    val topScore: Double
) {
    companion object {
        val EMPTY: PitchpipeWeightStats = PitchpipeWeightStats(
            total = 0,
            meanScore = 0.0,
            sumCountContribution = 0.0,
            sumSpanContribution = 0.0,
            topItemId = "",
            topScore = 0.0
        )
    }
}

/** 打分序列汇总计算器。 */
class PitchpipeWeightStatsSummarizer {

    fun summarize(scores: List<PitchpipeWeightScore>): PitchpipeWeightStats {
        if (scores.isEmpty()) {
            return PitchpipeWeightStats.EMPTY
        }
        val meanScore = scores.map { it.totalScore }.average()
        val sumCount = scores.map { it.countContribution }.sum()
        val sumSpan = scores.map { it.spanContribution }.sum()
        val top = scores.maxByOrNull { it.totalScore } ?: PitchpipeWeightScore.EMPTY
        return PitchpipeWeightStats(
            total = scores.size,
            meanScore = meanScore,
            sumCountContribution = sumCount,
            sumSpanContribution = sumSpan,
            topItemId = top.itemId,
            topScore = top.totalScore
        )
    }

    /**
     * 枚数贡献占比：枚数侧贡献 / 两侧贡献总和。
     * 适用条件：批次非空；两侧全零时返回 0，不除零。
     */
    fun countContributionRatio(stats: PitchpipeWeightStats): Double {
        val total = stats.sumCountContribution + stats.sumSpanContribution
        if (total <= 0.0) {
            return 0.0
        }
        return stats.sumCountContribution / total
    }

    /** 头部集中度：Top1 分数占批次总分的比例；空批次返回 0。 */
    fun topConcentration(stats: PitchpipeWeightStats): Double {
        val batchTotal = stats.meanScore * stats.total
        if (batchTotal <= 0.0) {
            return 0.0
        }
        return stats.topScore / batchTotal
    }

    /** 跨度侧贡献占比：与枚数侧占比互补，两侧和为 1。 */
    fun spanContributionRatio(stats: PitchpipeWeightStats): Double {
        val total = stats.sumCountContribution + stats.sumSpanContribution
        if (total <= 0.0) {
            return 0.0
        }
        return stats.sumSpanContribution / total
    }

    /** 贡献结构评语：枚数侧占优或跨度侧占优，接近均势时标为均衡。 */
    fun balanceComment(stats: PitchpipeWeightStats): String {
        if (stats.total == 0) {
            return "无打分条目"
        }
        val countRatio = countContributionRatio(stats)
        return when {
            countRatio > 0.6 -> "排序由枚数侧主导"
            countRatio < 0.4 -> "排序由跨度侧主导"
            else -> "两侧贡献接近均势"
        }
    }

    /** 头部条目数清单：取已排序序列前 N 个 id；N 大于批次长度时返回全量。 */
    fun topIds(ranked: List<PitchpipeWeightScore>, n: Int): List<String> {
        if (n <= 0) {
            return emptyList()
        }
        return ranked.take(n).map { it.itemId }
    }

    /** 枚数侧人均贡献；空批次返回 0，不除零。 */
    fun meanCountContribution(stats: PitchpipeWeightStats): Double {
        if (stats.total == 0) {
            return 0.0
        }
        return stats.sumCountContribution / stats.total
    }

    /** 跨度侧人均贡献；空批次返回 0，不除零。 */
    fun meanSpanContribution(stats: PitchpipeWeightStats): Double {
        if (stats.total == 0) {
            return 0.0
        }
        return stats.sumSpanContribution / stats.total
    }
}
