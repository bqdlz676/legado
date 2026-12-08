package io.legado.app.core.host.siftweight

import kotlin.math.abs
import kotlin.math.max

/** 双权重排序统计宿主：方案对比、名次漂移、贡献分解汇总与幂等复核。 */
class SiftWeightStats {

    /** 方案对比载体：两套方案的 TopK 交集、名次变动批次数与均分并列。 */
    data class SchemeCompare(
        val overlapTopK: Int,
        val totalTopK: Int,
        val rankSwitchCount: Int,
        val balancedAvgComposite: Double,
        val savingAvgComposite: Double,
        val balancedNetShareTotal: Double,
        val savingCostShareTotal: Double
    )

    /** 汇总单方案：均分、净段/耗段占比合计、名次榜首。 */
    data class SchemeSummary(
        val scheme: WeightScheme,
        val scored: Int,
        val avgComposite: Double,
        val avgNetShare: Double,
        val avgCostShare: Double,
        val topId: String?
    )

    /** 单方案汇总：空批次返回空标识与零值，不抛异常。 */
    fun summarize(result: SiftRankResult): SchemeSummary {
        val scores = result.scores
        val avgComposite = avg(scores.map { it.composite })
        val avgNetShare = avg(scores.map { it.netShare })
        val avgCostShare = avg(scores.map { it.costShare })
        val topId = scores.firstOrNull()?.batch?.id
        return SchemeSummary(result.scheme, scores.size, avgComposite, avgNetShare, avgCostShare, topId)
    }

    /**
     * 双方案对比：TopK 按标识求交集；名次变动指同一批次两方案名次不同。
     * 名次以标识对齐，避免顺序差异误判。
     */
    fun compareSchemes(balanced: SiftRankResult, saving: SiftRankResult): SchemeCompare {
        val balTop = balanced.topK.map { it.batch.id }.toSet()
        val savTop = saving.topK.map { it.batch.id }.toSet()
        val overlap = balTop.intersect(savTop).size
        val switches = rankSwitchCount(balanced, saving)
        val balAvg = avg(balanced.scores.map { it.composite })
        val savAvg = avg(saving.scores.map { it.composite })
        val balNetShare = balanced.scores.sumOf { it.netShare }
        val savCostShare = saving.scores.sumOf { it.costShare }
        return SchemeCompare(
            overlap,
            max(balTop.size, savTop.size),
            switches,
            balAvg,
            savAvg,
            balNetShare,
            savCostShare
        )
    }

    /** 名次变动计数：两方案名次表按标识对齐，名次差非零即记一次变动。 */
    fun rankSwitchCount(a: SiftRankResult, b: SiftRankResult): Int {
        val aRank = a.scores.associate { it.batch.id to it.rank }
        val bRank = b.scores.associate { it.batch.id to it.rank }
        val common = aRank.keys.intersect(bRank.keys)
        return common.count { aRank[it] != bRank[it] }
    }

    /** 贡献占比自检：每条得分两段占比之和应在容差内等于 1。 */
    fun sharesSumToOne(result: SiftRankResult, tolerance: Double = 1e-6): Boolean {
        return result.scores.all {
            abs(it.netShare + it.costShare - 1.0) <= tolerance
        }
    }

    /** 排名单调性：综合分必须非增排列，同分破平不破坏该口径。 */
    fun rankingMonotonic(result: SiftRankResult): Boolean {
        val composites = result.scores.map { it.composite }
        return composites.zipWithNext().all { (x, y) -> x >= y - 1e-9 }
    }

    /** 幂等复核：同方案同批次重复排序，名次与综合分逐条等值。 */
    fun isIdempotent(host: SiftWeightHost, batches: List<SiftBatch>, scheme: WeightScheme, topK: Int): Boolean {
        val first = host.rank(batches, scheme, topK)
        val second = host.rank(batches, scheme, topK)
        if (first.scores.size != second.scores.size) return false
        return first.scores.zip(second.scores).all { (x, y) ->
            x.batch.sameAs(y.batch) &&
                x.rank == y.rank &&
                abs(x.composite - y.composite) <= 1e-9 &&
                abs(x.netShare - y.netShare) <= 1e-9
        }
    }

    /** 平均净段得分：只统计有效批次，空列表回落零。 */
    fun avgNetScore(result: SiftRankResult): Double =
        avg(result.scores.map { it.netScore })

    /** 平均耗段得分：口径与净段一致，便于两方案横向对照。 */
    fun avgCostScore(result: SiftRankResult): Double =
        avg(result.scores.map { it.costScore })

    /** 榜首标识：名次第一的批次；空结果返回 null 由调用方兜底。 */
    fun topBatchId(result: SiftRankResult): String? =
        result.scores.firstOrNull()?.batch?.id

    /** 末位标识：综合分最低的批次，供复盘投料结构使用。 */
    fun bottomBatchId(result: SiftRankResult): String? {
        val last = result.scores.lastOrNull() ?: return null
        return last.batch?.id
    }

    /** 榜首驱动段：净段占比高于耗段占比记净率驱动，反之记耗篾驱动。 */
    fun topDriveSegment(result: SiftRankResult): String {
        val top = result.scores.firstOrNull() ?: return "无批次"
        return if (top.netShare >= top.costShare) "净率驱动" else "耗篾驱动"
    }

    /** 非法批次占比：校验失败批次占入参总数，空批次回落零。 */
    fun invalidRate(host: SiftWeightHost, batches: List<SiftBatch>): Double {
        if (batches.isEmpty()) return 0.0
        return host.invalidBatches(batches).size.toDouble() / batches.size
    }

    /** 两方案榜首是否一致：标识对齐，判断排产首选项是否随方案翻转。 */
    fun topConsistent(a: SiftRankResult, b: SiftRankResult): Boolean =
        topBatchId(a) == topBatchId(b)

    /** 综合分极差：榜首与末位分差，分差小说明批次水平接近，空列表回落零。 */
    fun compositeRange(result: SiftRankResult): Double {
        if (result.scores.isEmpty()) return 0.0
        val max = result.scores.maxOfOrNull { it.composite } ?: 0.0
        val min = result.scores.minOfOrNull { it.composite } ?: 0.0
        return max - min
    }

    /** 批量料效比均值：合法批次的净率/耗篾均值，非法批次不计入。 */
    fun avgEfficiency(host: SiftWeightHost, batches: List<SiftBatch>): Double {
        val valid = batches.filter { host.validate(it) == SiftErr.OK }
        if (valid.isEmpty()) return 0.0
        return avg(valid.map { host.efficiency(it.netRate01, it.stripCostG) })
    }

    /** 均值工具：空列表回落零值，杜绝除零。 */
    private fun avg(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sum() / values.size
    }
}
