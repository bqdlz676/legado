package io.legado.app.core.host.restangleweight

/**
 * 双权重排序批量统计。
 * 记录方案权重、有效/无效条目、平均总分、头名标识、两段平均占比与分数档分布。
 */
data class WeightStats(
    val schemeLabel: String,
    val schemeDescription: String,
    val balancedScheme: Boolean,
    val evennessWeight: Double,
    val glazeWeight: Double,
    val validCount: Int,
    val invalidCount: Int,
    val avgScore: Double,
    val avgEvennessShare: Double,
    val avgGlazeShare: Double,
    val evennessLead: Double,
    val topShare: Double,
    val avgEvennessContrib: Double,
    val avgGlazeContrib: Double,
    val avgEvennessNorm: Double,
    val avgGlazeNorm: Double,
    val scoreStdDev: Double,
    val topId: String,
    val cutoffScore: Double,
    val bandCounts: Map<String, Int>
) {
    companion object {
        /** 分数档标签：与百分制分数对应，供分布统计直接取用。 */
        const val BAND_HIGH = "优"
        const val BAND_GOOD = "良"
        const val BAND_MID = "中"
        const val BAND_LOW = "差"

        /** 空批次兜底：头名回空串，均值为零，不产生 NaN。 */
        fun empty(scheme: WeightScheme): WeightStats = WeightStats(
            schemeLabel = scheme.label,
            schemeDescription = scheme.description,
            balancedScheme = scheme == WeightScheme.BALANCED,
            evennessWeight = scheme.evennessWeight,
            glazeWeight = scheme.glazeWeight,
            validCount = 0,
            invalidCount = 0,
            avgScore = 0.0,
            avgEvennessShare = 0.0,
            avgGlazeShare = 0.0,
            evennessLead = 0.0,
            topShare = 0.0,
            avgEvennessContrib = 0.0,
            avgGlazeContrib = 0.0,
            avgEvennessNorm = 0.0,
            avgGlazeNorm = 0.0,
            scoreStdDev = 0.0,
            topId = "",
            cutoffScore = 0.0,
            bandCounts = emptyMap()
        )

        /**
         * 汇总一批排序结果。
         * 无效条目不计入均值；头名取名次第一的条目，空批次头名为空串。
         * 分数档按百分制划分：优 ≥80，良 60–80，中 40–60，差 <40。
         */
        fun compute(results: List<ScoreBreakdown>, scheme: WeightScheme): WeightStats {
            val valid = results.filter { it.valid }
            if (valid.isEmpty()) {
                return empty(scheme).copy(invalidCount = results.size)
            }
            val top = valid.minByOrNull { it.rank }
            val avgScore = valid.map { it.totalScore }.average()
            val avgEvennessShare = valid.map { it.evennessShare }.average()
            val avgGlazeShare = valid.map { it.glazeShare }.average()
            val evennessLead = avgEvennessShare - avgGlazeShare
            val totalSum = valid.sumOf { it.totalScore }
            val topShare = if (totalSum > 0.0) (top?.totalScore ?: 0.0) / totalSum else 0.0
            val avgEvennessContrib = valid.map { it.evennessContrib }.average()
            val avgGlazeContrib = valid.map { it.glazeContrib }.average()
            val avgEvennessNorm = valid.map { it.evennessNorm }.average()
            val avgGlazeNorm = valid.map { it.glazeNorm }.average()
            val scoreStdDev = stdDev(valid.map { it.totalScore })
            val bands = valid.groupingBy { it.band }.eachCount()
            val cutoffScore = valid.minOf { it.totalScore }
            return WeightStats(
                schemeLabel = scheme.label,
                schemeDescription = scheme.description,
                balancedScheme = scheme == WeightScheme.BALANCED,
                evennessWeight = scheme.evennessWeight,
                glazeWeight = scheme.glazeWeight,
                validCount = valid.size,
                invalidCount = results.size - valid.size,
                avgScore = avgScore,
                avgEvennessShare = avgEvennessShare,
                avgGlazeShare = avgGlazeShare,
                evennessLead = evennessLead,
                topShare = topShare,
                avgEvennessContrib = avgEvennessContrib,
                avgGlazeContrib = avgGlazeContrib,
                avgEvennessNorm = avgEvennessNorm,
                avgGlazeNorm = avgGlazeNorm,
                scoreStdDev = scoreStdDev,
                topId = top?.id ?: "",
                cutoffScore = cutoffScore,
                bandCounts = bands
            )
        }

        /** 标准差：样本离均差平方的均值开方；空列表回 0.0，避免除零。 */
        private fun stdDev(values: List<Double>): Double {
            if (values.isEmpty()) return 0.0
            val mean = values.average()
            val variance = values.map { (it - mean) * (it - mean) }.average()
            return Math.sqrt(variance)
        }

        /** 分数档归类：边界值归入较低一档，避免同一件跨两档；阈值引 Model 常量，不另写字面量。 */
        private fun bandOf(scorePercent: Double): String = when {
            scorePercent >= SCORE_HIGH -> BAND_HIGH
            scorePercent >= SCORE_GOOD -> BAND_GOOD
            scorePercent >= SCORE_MID -> BAND_MID
            else -> BAND_LOW
        }
    }
}
