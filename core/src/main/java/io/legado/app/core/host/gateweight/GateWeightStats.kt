package io.legado.app.core.host.gateweight

import kotlin.math.max
import kotlin.math.min

/**
 * 排序批次汇总快照。
 * 为什么贡献占比按上榜样本汇总：TopK 才是形制注记真正采纳的段位，
 * 全量样本的贡献结构不代表上榜段的构成。
 */
data class GateWeightStatsSnapshot(
    val segmentCount: Int,
    val avgScore: Double,
    val topId: String,
    val heightShare: Double,
    val thicknessShare: Double,
    val topKSize: Int,
    val scoreSpread: Double,
    val topDominance: Double,
    val medianScore: Double,
    val errorCode: Int
)

/**
 * 双权重排序统计宿主。
 * 口径：汇总上榜段的均分与两侧贡献占比，并支持两套方案的榜首一致性对比。
 */
object GateWeightStats {

    /** 上榜段平均分；空榜返回 0.0。 */
    fun averageScore(result: RankingResult): Double {
        if (result.top.isEmpty()) return 0.0
        return result.top.sumOf { it.score } / result.top.size
    }

    /** 上榜段墙高侧贡献合计。 */
    fun totalHeightContrib(result: RankingResult): Double =
        result.top.sumOf { it.heightContrib }

    /** 上榜段墙厚侧贡献合计。 */
    fun totalThicknessContrib(result: RankingResult): Double =
        result.top.sumOf { it.thicknessContrib }

    /** 上榜段整体墙高占比；两侧贡献合计为零时平分。 */
    fun heightShare(result: RankingResult): Double {
        val h = totalHeightContrib(result)
        val t = totalThicknessContrib(result)
        if (h + t <= 0.0) return 0.5
        return h / (h + t)
    }

    /** 上榜段整体墙厚占比，与高侧互补。 */
    fun thicknessShare(result: RankingResult): Double = 1.0 - heightShare(result)

    /** 榜首段 id；空榜返回空串，不返回 null。 */
    fun topId(result: RankingResult): String = result.top.firstOrNull()?.id ?: ""

    /** 榜首名次：正常恒为 1，空榜记 0。 */
    fun topRank(result: RankingResult): Int = result.top.firstOrNull()?.rank ?: 0

    /** 榜首段得分；空榜返回 0.0。 */
    fun topScore(result: RankingResult): Double = result.top.firstOrNull()?.score ?: 0.0

    /** 上榜段是否含指定 id：供复核某段是否进入 TopK。 */
    fun containsId(result: RankingResult, id: String): Boolean =
        result.top.any { it.id == id }

    /** 上榜段 id 去重计数：正常应等于上榜段数，重复 id 说明输入有重名。 */
    fun distinctIdCount(result: RankingResult): Int = result.top.map { it.id }.distinct().size

    /** 是否存在同分并列：相邻名次分差为零即并列，名次由 id 次序决定。 */
    fun hasTie(result: RankingResult): Boolean {
        for (i in 1 until result.top.size) {
            if (GateWeightHost.isTied(result.top[i - 1], result.top[i])) return true
        }
        return false
    }

    /** 上榜数是否达到申请的 TopK：不足说明样本量小于申请 K 值。 */
    fun isTopKFilled(result: RankingResult, requestedK: Int): Boolean =
        result.top.size >= requestedK && requestedK > 0

    /** 本次排序采用的方案名，原样带回供方案对比。 */
    fun schemeName(result: RankingResult): String = result.schemeName

    /**
     * 两套方案榜首是否一致。
     * 适用条件：两份结果都成功上榜；任一为空榜则判不一致，避免空榜被误记为共识。
     */
    fun schemeAgreement(a: RankingResult, b: RankingResult): Boolean {
        if (a.top.isEmpty() || b.top.isEmpty()) return false
        return a.top.first().id == b.top.first().id
    }

    /** 上榜段名次序列：供复核名次连续性与 TopK 截断。 */
    fun rankSequence(result: RankingResult): List<Int> =
        result.top.map { it.rank }

    /** 上榜段得分区间：最低分到最高分；空榜返回 (0,0)。 */
    fun scoreRange(result: RankingResult): Pair<Double, Double> {
        if (result.top.isEmpty()) return 0.0 to 0.0
        return result.top.minOf { it.score } to result.top.maxOf { it.score }
    }

    /** 相邻名次分差序列：榜首到次席、次席到三席，依此类推。 */
    fun rankGaps(result: RankingResult): List<Double> {
        val gaps = ArrayList<Double>()
        for (i in 1 until result.top.size) {
            gaps.add(result.top[i - 1].score - result.top[i].score)
        }
        return gaps
    }

    /**
     * 两套方案名次前缀重合长度：从榜首起连续同名的段数。
     * 适用条件：衡量方案切换对前段排序的扰动；空榜计 0。
     */
    fun commonPrefix(a: RankingResult, b: RankingResult): Int {
        val limit = min(a.top.size, b.top.size)
        var count = 0
        for (i in 0 until limit) {
            if (a.top[i].id == b.top[i].id) count += 1 else break
        }
        return count
    }

    /** 上榜段得分中位数：委托 Host 中位数口径，空榜返回 0.0。 */
    fun medianScore(result: RankingResult): Double =
        GateWeightHost.medianScore(result.top)

    /** 前 n 名段 id 列表；n 为负按 0 处理，超过上榜数取全部。 */
    fun topIds(result: RankingResult, n: Int): List<String> {
        val limit = min(max(n, 0), result.top.size)
        return result.top.take(limit).map { it.id }
    }

    /** 上榜名次 id 序列：按名次升序，供复核排序结果。 */
    fun rankList(result: RankingResult): List<String> = result.top.map { it.id }

    /** 方案切换对照：榜首是否一致与前缀重合长度打包返回。 */
    fun schemeSwitchSummary(a: RankingResult, b: RankingResult): Pair<Boolean, Int> =
        schemeAgreement(a, b) to commonPrefix(a, b)

    /** 单段平均墙高贡献：高侧贡献合计除以上榜数；空榜返回 0.0。 */
    fun avgHeightContrib(result: RankingResult): Double {
        if (result.top.isEmpty()) return 0.0
        return totalHeightContrib(result) / result.top.size
    }

    /** 单段平均墙厚贡献：厚侧贡献合计除以上榜数；空榜返回 0.0。 */
    fun avgThicknessContrib(result: RankingResult): Double {
        if (result.top.isEmpty()) return 0.0
        return totalThicknessContrib(result) / result.top.size
    }

    /** 每段双侧贡献明细：id 到 (高侧贡献, 厚侧贡献)，供落榜拆解排序依据。 */
    fun contributionMap(result: RankingResult): Map<String, Pair<Double, Double>> =
        result.top.associate { it.id to (it.heightContrib to it.thicknessContrib) }

    /** 上榜段数；空榜记 0。 */
    fun rankedCount(result: RankingResult): Int = result.top.size

    /** 上榜段最低分；空榜返回 0.0。 */
    fun minScore(result: RankingResult): Double = scoreRange(result).first

    /** 上榜段最高分；空榜返回 0.0。 */
    fun maxScore(result: RankingResult): Double = scoreRange(result).second

    /** 前两名 id 列表；不足两名按实际上榜数返回。 */
    fun topTwoIds(result: RankingResult): List<String> = topIds(result, 2)

    /** 榜首领先率：领先幅度除以上榜均分；均分零返回 0.0。 */
    fun dominanceRate(result: RankingResult): Double {
        val avg = averageScore(result)
        if (avg <= 0.0) return 0.0
        return GateWeightHost.topDominance(result.top) / avg
    }

    /**
     * 批次汇总主入口。
     * 空榜或非法结果仍返回确定快照，errorCode 原样带回供调用方识别。
     */
    fun summarize(result: RankingResult): GateWeightStatsSnapshot {
        return GateWeightStatsSnapshot(
            segmentCount = result.totalScored,
            avgScore = averageScore(result),
            topId = topId(result),
            heightShare = heightShare(result),
            thicknessShare = thicknessShare(result),
            topKSize = result.top.size,
            scoreSpread = GateWeightHost.scoreSpread(result.top),
            topDominance = GateWeightHost.topDominance(result.top),
            medianScore = medianScore(result),
            errorCode = result.errorCode
        )
    }
}
