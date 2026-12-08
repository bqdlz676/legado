package io.legado.app.core.host.cleanweight

/**
 * 排序结果汇总：分值跨度与两段贡献占比的批次均值。
 * 空结果给出零值确定对象，不抛异常。
 */
data class CleanWeightStatsSummary(
    val rowCount: Int,
    val avgCleanShare: Double,
    val avgCostShare: Double,
    val scoreSpread: Double,
    val cleanLedCount: Int,
    val costLedCount: Int,
    val bandCounts: Map<ScoreBand, Int>,
    val schemeName: String
)

object CleanWeightStats {

    /**
     * 汇总一次排序结果。
     * 分值跨度=最高分行-最低分行，反映批次箕次优劣是否拉开；空结果跨度记 0。
     * 两段占比均值分别求，合计应接近 1；占比已在宿主内归一，此处只做平均。
     */
    fun summarize(ranking: WeightRanking): CleanWeightStatsSummary {
        val rows = ranking.rows
        val count = rows.size
        if (count == 0) {
            return CleanWeightStatsSummary(0, 0.0, 0.0, 0.0, 0, 0, emptyMap(), ranking.schemeName)
        }
        val avgClean = rows.sumOf { it.cleanShare } / count
        val avgCost = rows.sumOf { it.costShare } / count
        val maxScore = rows.maxByOrNull { it.score }?.score ?: 0.0
        val minScore = rows.minByOrNull { it.score }?.score ?: 0.0
        // 清杂主导：清杂段占比过半；其余记耗篾主导；平手（各 0.5）归入耗篾侧。
        val cleanLed = rows.count { it.cleanShare > 0.5 }
        val costLed = count - cleanLed
        val bandCounts = LinkedHashMap<ScoreBand, Int>()
        for (band in ScoreBand.values()) {
            bandCounts[band] = 0
        }
        for (row in rows) {
            val band = CleanWeightHost.bandOf(row.score)
            bandCounts[band] = (bandCounts[band] ?: 0) + 1
        }
        return CleanWeightStatsSummary(
            rowCount = count,
            avgCleanShare = avgClean,
            avgCostShare = avgCost,
            scoreSpread = maxScore - minScore,
            cleanLedCount = cleanLed,
            costLedCount = costLed,
            bandCounts = bandCounts,
            schemeName = ranking.schemeName
        )
    }

    /** TopK 平均得分：前列箕次的分值基线；TopK 为空记 0，避免除零。 */
    fun topKMeanScore(ranking: WeightRanking): Double {
        if (ranking.topK.isEmpty()) return 0.0
        return ranking.topK.sumOf { it.score } / ranking.topK.size
    }

    /** 方案切换前后名次差概数：返回前列 id 集合，供上层比对两套方案的取舍。 */
    fun topKIds(ranking: WeightRanking): List<String> = ranking.topK.map { it.id }

    /** 前列分值集中度：TopK 分之和/全量分之和；全量和为 0 记 0，避免除零。 */
    fun topKScoreShare(ranking: WeightRanking): Double {
        val total = ranking.rows.sumOf { it.score }
        if (total <= EPS_LOCAL) return 0.0
        return ranking.topK.sumOf { it.score } / total
    }

    /** 指定档位条数：供报表单点核对。 */
    fun countOfBand(ranking: WeightRanking, band: ScoreBand): Int =
        ranking.rows.count { CleanWeightHost.bandOf(it.score) == band }

    /** 优档占比：优档条数/全量条数；空表记 0，避免除零。 */
    fun excellentRate(ranking: WeightRanking): Double {
        if (ranking.rows.isEmpty()) return 0.0
        return countOfBand(ranking, ScoreBand.EXCELLENT).toDouble() / ranking.rows.size
    }

    /** 差档条数：供排产识别需重做的箕次。 */
    fun poorCount(ranking: WeightRanking): Int =
        countOfBand(ranking, ScoreBand.POOR)

    private const val EPS_LOCAL = 1e-12
}
