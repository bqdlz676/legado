package io.legado.app.core.host.curdlewweight

/**
 * CurdlewStats —— 双权重排序统计。
 * 汇总上榜批次的分数分布、主导贡献段，以及两套方案的名次摆动。
 */
class CurdlewStats {

    /** 分数汇总：榜首、榜尾、均分、上榜条数、非法条数、出成段总占比。 */
    data class WeightSummary(
        val top: CurdlewRanked?,
        val bottom: CurdlewRanked?,
        val avgScore: Double,
        val validCount: Int,
        val invalidCount: Int,
        val avgYieldShare: Double,
    )

    /**
     * 汇总一次排序出参。
     * 空榜时榜首榜尾为 null、均分为 0；调用侧先判 validCount 再取榜首。
     */
    fun summarize(outcome: CurdlewOutcome): WeightSummary {
        val list = outcome.ranked
        if (list.isEmpty()) {
            return WeightSummary(null, null, 0.0, 0, outcome.invalidIds.size, 0.0)
        }
        val avgScore = list.sumOf { it.score } / list.size
        val avgYieldShare = list.sumOf { it.contribution.yieldShare } / list.size
        return WeightSummary(
            top = list.first(),
            bottom = list.last(),
            avgScore = avgScore,
            validCount = list.size,
            invalidCount = outcome.invalidIds.size,
            avgYieldShare = avgYieldShare,
        )
    }

    /**
     * 两套方案名次摆动条数：名次不一致即记一次摆动。
     * 用途：判断换方案会不会大改排产顺序；摆动多说明出成与省柴互相拉扯。
     */
    fun schemeFlipCount(records: List<CurdlewRecord>): Int {
        val host = CurdlewHost()
        val pairs = host.compareSchemes(records)
        return pairs.count { (_, ranks) -> ranks.first != ranks.second }
    }

    /** 上榜批次出成段得分合计：复盘整批靠出成还是靠省柴。 */
    fun totalYieldPart(outcome: CurdlewOutcome): Double =
        outcome.ranked.sumOf { it.contribution.yieldPart }

    /** 上榜批次耗柴段得分合计：与出成段合计对照看贡献结构。 */
    fun totalFuelPart(outcome: CurdlewOutcome): Double =
        outcome.ranked.sumOf { it.contribution.fuelPart }

    /**
     * 整批两段总占比：分母为两段得分之和；和为零时各记 0.5，防除零。
     */
    fun overallShares(outcome: CurdlewOutcome): Pair<Double, Double> {
        val y = totalYieldPart(outcome)
        val f = totalFuelPart(outcome)
        val sum = y + f
        return if (sum <= 0.0) 0.5 to 0.5 else y / sum to f / sum
    }

    /** 取前 n 条：n 越界时按全量返回，不抛异常。 */
    fun topN(outcome: CurdlewOutcome, n: Int): List<CurdlewRanked> {
        if (n <= 0) return emptyList()
        return outcome.ranked.take(n)
    }

    /** 上榜批次号清单：供排产单逐条核对。 */
    fun rankedIds(outcome: CurdlewOutcome): List<String> =
        outcome.ranked.map { it.record.batchId }

    /** 非法批次是否全部被剔除：上榜里不允许出现空号或 NaN 指标。 */
    fun noInvalidLeak(outcome: CurdlewOutcome): Boolean =
        outcome.ranked.all {
            it.record.batchId.isNotBlank() &&
                !it.record.yieldRate.isNaN() &&
                !it.record.fuelKg.isNaN() &&
                it.record.yieldRate >= 0.0 &&
                it.record.fuelKg >= 0.0
        }

    /** 档位分桶：按总分三档归类；宿主传入以复用同一套分数线。 */
    fun bandBuckets(outcome: CurdlewOutcome, host: CurdlewHost): Map<Int, Int> {
        val bucket = LinkedHashMap<Int, Int>()
        for (item in outcome.ranked) {
            val code = host.bandOf(item.score).bandCode
            bucket[code] = (bucket[code] ?: 0) + 1
        }
        return bucket
    }

    /** 最高总分；空榜记 0，不抛异常。 */
    fun maxScore(outcome: CurdlewOutcome): Double =
        outcome.ranked.maxOfOrNull { it.score } ?: 0.0

    /** 最低总分；空榜记 0。 */
    fun minScore(outcome: CurdlewOutcome): Double =
        outcome.ranked.minOfOrNull { it.score } ?: 0.0

    /**
     * 主导贡献段：整批出成段总占比过半记“出成主导”，否则“耗柴主导”。
     * 用途：判断这批名次主要靠什么拉开，指导下一批改出成还是改省柴。
     */
    fun dominantSegment(outcome: CurdlewOutcome): String {
        val (yieldShare, fuelShare) = overallShares(outcome)
        return if (yieldShare >= fuelShare) "出成主导" else "耗柴主导"
    }

    /** 方案名次摆动最大幅度：名次差绝对值的最大值；空批记 0。 */
    fun maxRankDelta(records: List<CurdlewRecord>, host: CurdlewHost): Int {
        val delta = host.rankDelta(records)
        return delta.values.maxOfOrNull { kotlin.math.abs(it) } ?: 0
    }

    /** 并列条数：透传宿主判定，供区分“分数接近”与“完全并列”。 */
    fun tieCount(outcome: CurdlewOutcome, host: CurdlewHost): Int =
        host.tieCount(outcome)

    /** 上榜批次平均出成段占比：高于 0.5 说明上榜批次普遍靠出成取胜。 */
    fun avgYieldShare(outcome: CurdlewOutcome): Double {
        if (outcome.ranked.isEmpty()) return 0.0
        return outcome.ranked.sumOf { it.contribution.yieldShare } / outcome.ranked.size
    }

    /** 优档条数：综合靠前、优先排产的批次；没有则记 0。 */
    fun countBandA(outcome: CurdlewOutcome, host: CurdlewHost): Int =
        bandBuckets(outcome, host)[CurdlewBand.A] ?: 0

    /** 差档条数：综合靠后、需要复盘工艺或燃料的批次。 */
    fun countBandC(outcome: CurdlewOutcome, host: CurdlewHost): Int =
        bandBuckets(outcome, host)[CurdlewBand.C] ?: 0

    /** 分数极差：最高减最低，衡量批次间拉开程度；空榜记 0。 */
    fun scoreSpread(outcome: CurdlewOutcome): Double =
        maxScore(outcome) - minScore(outcome)
}
