package io.legado.app.core.host.corridorweight

import kotlin.math.max

/**
 * 权重结果汇总：贡献占比、均分、头部景点、档位分布，以及两套方案的头部重合度与稳定度。
 * 空结果返回全零确定对象，不抛异常、不返回 null。
 */
data class WeightSummary(
    val spotCount: Int,
    val totalDepthContrib: Double,
    val totalTimeContrib: Double,
    val depthShare: Double,
    val timeShare: Double,
    val avgScore: Double,
    val topId: String
) {
    /** 综合分量合计：两项贡献之和，供对账。 */
    val totalScore: Double
        get() = totalDepthContrib + totalTimeContrib
}

/** 方案对照结果：两套方案头部名单与交集。 */
data class SchemeComparison(
    val schemeA: String,
    val schemeB: String,
    val overlap: List<String>,
    val overlapCount: Int
)

/** 档位计数：高、中、低三档各多少景点。 */
data class ScoreBandTally(
    val high: Int,
    val mid: Int,
    val low: Int,
    val total: Int
)

/** 汇总门面：纯函数，同一份结果重复调用一致。 */
class WeightStats {

    /**
     * 汇总单份排序结果。
     * 占比口径：景深贡献占两项贡献合计的比例；合计为 0 时两项占比都记 0，避免除零。
     * 适用条件：result 可为空结果；topId 在无景点时记空串。
     */
    fun summarize(result: WeightResult): WeightSummary {
        val list = result.topK
        if (list.isEmpty()) {
            return WeightSummary(0, 0.0, 0.0, 0.0, 0.0, 0.0, "")
        }
        val depth = list.sumOf { it.depthContribution }
        val time = list.sumOf { it.timeContribution }
        val total = depth + time
        val depthShare = if (total > 0.0) depth / total else 0.0
        val timeShare = if (total > 0.0) time / total else 0.0
        val avg = list.map { it.totalScore }.average()
        val top = list.firstOrNull()?.id ?: ""
        return WeightSummary(list.size, depth, time, depthShare, timeShare, avg, top)
    }

    /**
     * 对照两套方案的头部名单：按 id 求交集，保持 A 方案的顺序。
     * 为什么看交集：交集高说明两类权重下头部稳定，方案切换不改变主节点；交集低说明排序受权重取向影响大。
     */
    fun compareSchemes(a: WeightResult, b: WeightResult): SchemeComparison {
        val idsA = a.topK.map { it.id }
        val idsB = b.topK.map { it.id }.toSet()
        val overlap = idsA.filter { it in idsB }
        return SchemeComparison(a.schemeName, b.schemeName, overlap, overlap.size)
    }

    /**
     * 方案稳定度：交集数除以两套方案头部名单的较大长度，取值 0–1。
     * 适用条件：两套头部都为空时稳定度记 0；比值口径让不同 K 下也可比较。
     */
    fun stability(a: WeightResult, b: WeightResult): SchemeStability {
        val comparison = compareSchemes(a, b)
        val denom = max(a.topK.size, b.topK.size)
        val rate = if (denom == 0) 0.0 else comparison.overlapCount.toDouble() / denom
        return SchemeStability(a.schemeName, b.schemeName, comparison.overlapCount, rate)
    }

    /**
     * 档位计数：以批次均值为基准划分高、中、低。
     * 适用条件：空结果返回全零；均值为 0 时全部归中。
     */
    fun bandTally(result: WeightResult, host: WeightHost): ScoreBandTally {
        val summary = summarize(result)
        var high = 0
        var mid = 0
        var low = 0
        for (spot in result.topK) {
            when (host.bandOf(spot, summary.avgScore)) {
                ScoreBand.HIGH -> high += 1
                ScoreBand.MID -> mid += 1
                ScoreBand.LOW -> low += 1
            }
        }
        return ScoreBandTally(high, mid, low, result.topK.size)
    }

    /** 头部与尾部分割：前 half 为头部，其余为尾部；单数时头部向上取整。 */
    fun splitHeadTail(result: WeightResult): Pair<List<WeightedSpot>, List<WeightedSpot>> {
        val list = result.topK
        val headSize = (list.size + 1) / 2
        return list.take(headSize) to list.drop(headSize)
    }

    /**
     * 校验贡献分解是否自洽：每个景点两项贡献之和与综合分差值在容差内。
     * 适用条件：界面层或 CI 用来抓“分解对不上总分”的回归；空表返回 true。
     */
    fun decompositionBalanced(result: WeightResult, tolerance: Double = 1e-9): Boolean {
        return result.topK.all {
            val sum = it.depthContribution + it.timeContribution
            kotlin.math.abs(sum - it.totalScore) <= tolerance
        }
    }

    /** 名次一致数：两套方案里名次相同的景点个数，用于评估排序稳定性。 */
    fun rankAgreement(a: WeightResult, b: WeightResult): Int {
        val mapB = b.topK.associateBy { it.id }
        return a.topK.count { spot -> mapB[spot.id]?.rank == spot.rank }
    }

    /** 头部占比：头部条数占总条数的比例；空表回 0。 */
    fun headRatio(result: WeightResult): Double {
        if (result.topK.isEmpty()) {
            return 0.0
        }
        val (head, _) = splitHeadTail(result)
        return head.size.toDouble() / result.topK.size
    }

    /**
     * 平均单项贡献：批次内景深贡献与游时贡献的均值，成对返回。
     * 适用条件：空结果返回 (0, 0)；均值口径与 summarize 的合计口径一致。
     */
    fun averageContribution(result: WeightResult): Pair<Double, Double> {
        if (result.topK.isEmpty()) {
            return 0.0 to 0.0
        }
        val depth = result.topK.map { it.depthContribution }.average()
        val time = result.topK.map { it.timeContribution }.average()
        return depth to time
    }
}
