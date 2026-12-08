package io.legado.app.core.host.stripgaugeweight

/**
 * 双权重排序的统计派生（Stats 层）。
 *
 * 单批看分数离散度与贡献结构；两套方案对比看头名是否随权重切换而换位。
 */
data class GaugeStats(
    val entryCount: Int,
    val topKCount: Int,
    val scoreSpread: Double,
    val avgScore: Double,
    val avgAreaShare: Double,
    val avgTimeShare: Double,
    val areaContribTotal: Double,
    val timeContribTotal: Double
)

data class SchemeComparison(
    val balancedTopId: String,
    val areaFirstTopId: String,
    val balancedTopScore: Double,
    val areaFirstTopScore: Double,
    val topChanged: Boolean
)

/** 档位分布条目：某一金/银/铜档的条数与占比。 */
data class TierStat(val tier: RankTier, val count: Int, val share: Double)

class StripgaugeWeightStatsHost(private val ranker: StripgaugeWeightHost = StripgaugeWeightHost()) {

    /** 汇总单批排序结果。 */
    fun summarize(result: GaugeResult): GaugeStats {
        val entries = result.entries
        if (entries.isEmpty()) {
            return GaugeStats(0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val scores = entries.map { it.totalScore }
        val lo = scores.minOrNull() ?: 0.0
        val hi = scores.maxOrNull() ?: 0.0
        val spread = hi - lo
        val avgScore = scores.average()
        val avgAreaShare = entries.map { it.areaShare }.average()
        val avgTimeShare = entries.map { it.timeShare }.average()
        val areaContribTotal = entries.sumOf { it.areaContrib }
        val timeContribTotal = entries.sumOf { it.timeContrib }

        return GaugeStats(
            entryCount = entries.size,
            topKCount = result.topK.size,
            scoreSpread = spread,
            avgScore = avgScore,
            avgAreaShare = avgAreaShare,
            avgTimeShare = avgTimeShare,
            areaContribTotal = areaContribTotal,
            timeContribTotal = timeContribTotal
        )
    }

    /**
     * 同一批席品在两套方案下各排一次，比头名。
     * 为什么各排一次：归一化只在方案内做，权重改变会同时改变贡献结构，不能只改权重复用分数。
     */
    fun compareSchemes(entries: List<GaugeEntry>): SchemeComparison {
        val balanced = ranker.rank(entries, WeightScheme.BALANCED, 1)
        val areaFirst = ranker.rank(entries, WeightScheme.AREA_FIRST, 1)

        val balancedTop = balanced.topK.firstOrNull()
        val areaFirstTop = areaFirst.topK.firstOrNull()

        val balancedId = balancedTop?.id ?: ""
        val areaFirstId = areaFirstTop?.id ?: ""
        val balancedScore = balancedTop?.totalScore ?: 0.0
        val areaFirstScore = areaFirstTop?.totalScore ?: 0.0

        return SchemeComparison(
            balancedTopId = balancedId,
            areaFirstTopId = areaFirstId,
            balancedTopScore = balancedScore,
            areaFirstTopScore = areaFirstScore,
            topChanged = balancedId.isNotEmpty() && balancedId != areaFirstId
        )
    }

    /** 档位分布：占比按有效条目数计，空批各档记零。 */
    fun tierDistribution(result: GaugeResult): List<TierStat> {
        val entries = result.entries
        return RankTier.entries.map { tier ->
            val count = entries.count { RankTier.tierOf(it.totalScore) == tier }
            val share = if (entries.isNotEmpty()) count.toDouble() / entries.size else 0.0
            TierStat(tier, count, share)
        }
    }

    /** 两套方案头名分差：面积优先头名减均衡头名，为正表示面积优先抬高分。 */
    fun topScoreGap(comparison: SchemeComparison): Double =
        comparison.areaFirstTopScore - comparison.balancedTopScore

    /** 贡献结构比：面积贡献占两项贡献之和的比例；全零记 0，禁除零。 */
    fun areaContribShare(result: GaugeResult): Double {
        val area = result.entries.sumOf { it.areaContrib }
        val time = result.entries.sumOf { it.timeContrib }
        val total = area + time
        return if (total > 0.0) area / total else 0.0
    }

    /** 头名总分：无有效条目记 0。 */
    fun topScore(result: GaugeResult): Double =
        result.topK.firstOrNull()?.totalScore ?: 0.0
}
