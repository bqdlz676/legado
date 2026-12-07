package io.legado.app.core.host.colorfastweight

/**
 * 排序结果统计：把 [WeightReport] 汇总成选品口径台账（纯 JVM，无 IO）。
 * 空报告各均值为 0，不返 null；贡献占比单独归集，便于看两段倾向。
 */

/**
 * 方案对照小结：两套方案榜首是否换位，差多少。
 * @param balancedTop 均衡方案榜首编号
 * @param economyTop 省绸优先方案榜首编号
 * @param topSwitched 两方案榜首是否不同
 */
data class SchemeDrift(
    val balancedTop: String,
    val economyTop: String,
    val topSwitched: Boolean,
)

/**
 * 排序汇总结果。
 * @param entryCount 报告内条目数
 * @param avgScore 条目综合分均值
 * @param bestScore 最高综合分
 * @param worstScore 最低综合分
 * @param avgFidelityShare 仿真段贡献占比均值
 * @param avgEconomyShare 耗绸段贡献占比均值
 * @param scheme 报告所用方案
 */
data class WeightStats(
    val entryCount: Int,
    val avgScore: Double,
    val bestScore: Double,
    val worstScore: Double,
    val avgFidelityShare: Double,
    val avgEconomyShare: Double,
    val scheme: WeightScheme,
)

/** 汇总器：只读报告，不持有可变状态，可重复调用。 */
class ColorfastweightStats {

    /** 汇总一份排序报告；空表即得零值台账。 */
    fun summarize(report: WeightReport): WeightStats {
        val entries = report.entries
        val avgScore = if (entries.isEmpty()) 0.0 else entries.map { it.totalScore }.average()
        val best = if (entries.isEmpty()) 0.0 else entries.maxOf { it.totalScore }
        val worst = if (entries.isEmpty()) 0.0 else entries.minOf { it.totalScore }
        val avgFShare = if (entries.isEmpty()) 0.0 else entries.map { it.fidelityShare }.average()
        val avgEShare = if (entries.isEmpty()) 0.0 else entries.map { it.economyShare }.average()

        return WeightStats(
            entryCount = entries.size,
            avgScore = avgScore,
            bestScore = best,
            worstScore = worst,
            avgFidelityShare = avgFShare,
            avgEconomyShare = avgEShare,
            scheme = report.scheme,
        )
    }

    /** 两方案榜首对照：榜首不同记为换位，供选品会讨论权重取向。 */
    fun drift(balancedTop: String, economyTop: String): SchemeDrift =
        SchemeDrift(
            balancedTop = balancedTop,
            economyTop = economyTop,
            topSwitched = balancedTop.isNotBlank() && balancedTop != economyTop,
        )

    /** 得分跨度：最高减最低，跨度小说明候选水平接近；空报告返 0。 */
    fun scoreSpread(stats: WeightStats): Double = stats.bestScore - stats.worstScore

    /** 耗绸段倾向：平均耗绸占比过半即偏省绸，供方案勾选提示。 */
    fun leansEconomy(stats: WeightStats): Boolean = stats.avgEconomyShare > 0.5

    /** 各得分档位计数：上品/中品/次品各几条，空报告全 0。 */
    fun bandCounts(entries: List<ScoredEntry>): Map<ScoreBand, Int> =
        entries.groupingBy { ScoreBand.of(it.totalScore) }.eachCount()

    /** 前 N 条平均综合分：N ≤ 0 或条目为空返 0，避免除零。 */
    fun topNAvg(entries: List<ScoredEntry>, n: Int): Double {
        if (n <= 0 || entries.isEmpty()) return 0.0
        val head = entries.take(n)
        return head.map { it.totalScore }.average()
    }

    /** 上品占比：条目为空返 0；主推备货比例参考。 */
    fun upperShare(entries: List<ScoredEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val upper = entries.count { ScoreBand.of(it.totalScore) == ScoreBand.UPPER }
        return upper.toDouble() / entries.size
    }

    /** 得分三分位计数：低 / 中 / 高三段，供得分分布直方展示。 */
    fun thirds(entries: List<ScoredEntry>): List<Int> {
        val low = entries.count { it.totalScore < 1.0 / 3.0 }
        val mid = entries.count { it.totalScore >= 1.0 / 3.0 && it.totalScore < 2.0 / 3.0 }
        val high = entries.count { it.totalScore >= 2.0 / 3.0 }
        return listOf(low, mid, high)
    }

    /** 条目内最低耗绸量；空表返 0，供省绸底线参考。 */
    fun minConsumption(entries: List<ScoredEntry>): Double =
        entries.minOfOrNull { it.candidate.consumption } ?: 0.0

    /** 仿真段平均占比：与耗绸占比互补，空表返 0。 */
    fun avgFidelityShare(stats: WeightStats): Double = stats.avgFidelityShare

    /** 得分最低条目所属档位；空报告返次品占位。 */
    fun worstBand(stats: WeightStats): ScoreBand = ScoreBand.of(stats.worstScore)

    /** 两段占比之差：耗绸占比减仿真占比，正值偏省绸，负值偏仿真。 */
    fun shareBias(stats: WeightStats): Double =
        stats.avgEconomyShare - stats.avgFidelityShare

    /** 报告所用方案清单：单报告只含一套，供对照展示。 */
    fun schemeList(report: WeightReport): List<WeightScheme> = listOf(report.scheme)

    /** 报告跳过条数透传；空报告为 0。 */
    fun skippedOf(report: WeightReport): Int = report.skipped

    /** 有效候选数透传；与跳过数互补。 */
    fun evaluatedOf(report: WeightReport): Int = report.evaluated

    /** 报告请求的 TopK 条数透传；与实际条目数对照看截断。 */
    fun requestedTopK(report: WeightReport): Int = report.topK
}
