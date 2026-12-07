package io.legado.app.core.host.terraceweight

/**
 * 排序批次汇总：对打分结果做均分、最高分、榜首与两段占比统计，纯函数无副作用。
 * 适用条件：空批次返回全零汇总对象；占比以总分为分母，总分为零时记零避免除零。
 */
data class WeightStats(
    val sourceCount: Int,
    val meanScore: Double,
    val minScore: Double,
    val maxScore: Double,
    val top1Id: String,
    val schemeLabel: String,
    val meanLengthSegment: Double,
    val meanTierSegment: Double,
    val totalLengthSegment: Double,
    val totalTierSegment: Double,
    val lengthShare: Double,
    val bandCounts: List<ScoreBandCount>,
    val spread: ScoreSpread,
    val topIds: List<String>,
    val highBandCount: Int,
    val lowBandCount: Int
)

class TerraceWeightStats {

    private val host = TerraceWeightHost()

    /** 汇总入口：从一次排序结果聚合批次统计量 */
    fun summarize(result: WeightResult): WeightStats {
        val items = result.items
        val meanScore = averageOf(items.map { it.score })
        val minScore = items.minOfOrNull { it.score } ?: 0.0
        val maxScore = items.maxOfOrNull { it.score } ?: 0.0
        val top1 = result.topK.firstOrNull()
        val meanLength = averageOf(items.map { it.lengthSegment })
        val meanTier = averageOf(items.map { it.tierSegment })
        val totalLength = items.sumOf { it.lengthSegment }
        val totalTier = items.sumOf { it.tierSegment }
        // 通长段占比：批次两段总量中通长段的份额，反映廊长对排序的贡献程度
        val totalMean = totalLength + totalTier
        val share = if (totalMean <= 0.0) 0.0 else totalLength / totalMean
        // 分值分档分布：复用宿主分档口径，高、中、低三档逐档计数
        val bandCounts = ScoreBand.values().map { band ->
            ScoreBandCount(band, items.count { host.scoreBand(it.score) == band })
        }
        val spread = host.scoreSpread(items)
        val topIds = result.topK.map { it.id }
        val highBandCount = bandCounts.firstOrNull { it.band == ScoreBand.HIGH }?.count ?: 0
        val lowBandCount = bandCounts.firstOrNull { it.band == ScoreBand.LOW }?.count ?: 0
        return WeightStats(
            sourceCount = result.sourceCount,
            meanScore = meanScore,
            minScore = minScore,
            maxScore = maxScore,
            top1Id = top1?.id ?: "",
            schemeLabel = result.scheme.label,
            meanLengthSegment = meanLength,
            meanTierSegment = meanTier,
            totalLengthSegment = totalLength,
            totalTierSegment = totalTier,
            lengthShare = share,
            bandCounts = bandCounts,
            spread = spread,
            topIds = topIds,
            highBandCount = highBandCount,
            lowBandCount = lowBandCount
        )
    }

    /** 均值兜底：空列表返回 0.0，避免除零 */
    private fun averageOf(values: List<Double>): Double =
        if (values.isEmpty()) 0.0 else values.sum() / values.size
}
