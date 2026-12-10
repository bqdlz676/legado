package io.legado.app.core.host.powderfineweight

/** 双权重排序汇总：统计均分、两段贡献均值、达标线以上批次与档位分布，空列表回零值。 */
class PowderfineweightStats {

    /** 摘要：mean* 为全量名次表口径，belowThresholdCount 为低于指定分线的批次数。 */
    data class WeightSummary(
        val totalCount: Int,
        val meanScore: Double,
        val meanQualContrib: Double,
        val meanTimeContrib: Double,
        val topScore: Double,
        val belowThresholdCount: Int,
        val tierCounts: Map<RankTier, Int>
    )

    /** 汇总入口：空结果回全零；threshold 为综合分达标线，默认 0 不裁剪。 */
    fun summarize(result: RankResult, threshold: Double = 0.0): WeightSummary {
        val host = PowderfineweightHost()
        val rows = result.allRanked
        if (rows.isEmpty()) {
            return WeightSummary(0, 0.0, 0.0, 0.0, 0.0, 0, RankTier.values().associateWith { 0 })
        }
        val scoreSum = rows.sumOf { it.score }
        val qualSum = rows.sumOf { it.qualContrib }
        val timeSum = rows.sumOf { it.timeContrib }
        val tierCounts = RankTier.values().associateWith { tier ->
            rows.count { host.tierOf(it.score) == tier }
        }
        return WeightSummary(
            totalCount = rows.size,
            meanScore = scoreSum / rows.size,
            meanQualContrib = qualSum / rows.size,
            meanTimeContrib = timeSum / rows.size,
            topScore = rows.maxOfOrNull { it.score } ?: 0.0,
            belowThresholdCount = rows.count { it.score < threshold },
            tierCounts = tierCounts
        )
    }

    /**
     * 两套方案均分对照：同一批数据分别跑 BALANCED 与 FINE_PRIORITY，
     * 返回各方案均分，供台账判断换权重后排序松紧是否漂移。空列表两方案均记 0。
     */
    fun compareSchemeMeans(batches: List<WeightBatch>): Map<WeightScheme, Double> {
        val host = PowderfineweightHost()
        if (batches.isEmpty()) {
            return WeightScheme.values().associateWith { 0.0 }
        }
        return WeightScheme.values().associateWith { scheme ->
            val result = host.rank(batches, scheme, batches.size)
            val rows = result.allRanked
            if (rows.isEmpty()) 0.0 else rows.sumOf { it.score } / rows.size
        }
    }

    /** 贡献结构：细度段贡献占总贡献的比例，空列表记 0，用于判断排序是否被工时主导。 */
    fun qualContributionShare(result: RankResult): Double {
        val rows = result.allRanked
        if (rows.isEmpty()) return 0.0
        val qualSum = rows.sumOf { it.qualContrib }
        val timeSum = rows.sumOf { it.timeContrib }
        val total = qualSum + timeSum
        if (total <= 0.0) return 0.0
        return qualSum / total
    }

    /** 名次顺序：返回按当前排名排列的批次号列表，便于与其他方案顺序做对照。 */
    fun orderedBatchIds(result: RankResult): List<String> {
        return result.allRanked.map { it.batchId }
    }

    /** 分散度：综合分最高与最低之差；空表或单条记 0，数值越大批次表现越不齐。 */
    fun scoreDispersion(result: RankResult): Double {
        val rows = result.allRanked
        if (rows.size <= 1) return 0.0
        val scores = rows.map { it.score }
        return (scores.maxOrNull() ?: 0.0) - (scores.minOrNull() ?: 0.0)
    }

    /**
     * 贡献失衡度：逐条 |细度占比 − 工时占比| 的均值。
     * 越接近 1 说明排序几乎由单一段决定；越接近 0 说明两段贡献均衡。空表记 0。
     */
    fun contributionImbalance(result: RankResult): Double {
        val rows = result.allRanked
        if (rows.isEmpty()) return 0.0
        val sum = rows.sumOf { kotlin.math.abs(it.qualShare - it.timeShare) }
        return sum / rows.size
    }

    /** 达标清单：综合分不低于 threshold 的批次，名次顺序保留；空表回空。 */
    fun aboveThreshold(result: RankResult, threshold: Double): List<ScoredBatch> {
        val host = PowderfineweightHost()
        return host.filterByThreshold(result, threshold)
    }

    /** 各方案榜首批次号：同一批数据在两套权重下分别取第一名，空列表回 null。 */
    fun bestBatchPerScheme(batches: List<WeightBatch>): Map<WeightScheme, String?> {
        val host = PowderfineweightHost()
        return WeightScheme.values().associateWith { scheme ->
            val result = host.rank(batches, scheme, 1)
            host.bestBatch(result)?.batchId
        }
    }

    /**
     * 两版名次一致度：同一名次位置上批次号相同的个数。
     * 用于判断切换权重方案后排位是否稳定；两表长度不一致时按较短表逐位比对。
     */
    fun rankAgreement(first: RankResult, second: RankResult): Int {
        val a = first.allRanked
        val b = second.allRanked
        val common = minOf(a.size, b.size)
        var agree = 0
        for (index in 0 until common) {
            if (a[index].batchId == b[index].batchId) agree += 1
        }
        return agree
    }

    /** A 档批次数：综合分达到优等线的批次，供排产优先复碾清单取用。 */
    fun tierACount(result: RankResult): Int {
        val host = PowderfineweightHost()
        return result.allRanked.count { host.tierOf(it.score) == RankTier.A }
    }

    /**
     * 低于指定档位的批次数：档位顺序由粗到细，低于 target 即排位更差的档。
     * 用于台账圈出待改进与落后批次；空表记 0。
     */
    fun belowTierCount(result: RankResult, target: RankTier): Int {
        val host = PowderfineweightHost()
        val order = RankTier.values()
        val targetIndex = order.indexOf(target)
        return result.allRanked.count {
            order.indexOf(host.tierOf(it.score)) > targetIndex
        }
    }

    /** 批次号集合：返回名次表内全部批次号，供与原始清单做差集核对。 */
    fun batchIdSet(result: RankResult): Set<String> {
        return result.allRanked.map { it.batchId }.toSet()
    }
}
