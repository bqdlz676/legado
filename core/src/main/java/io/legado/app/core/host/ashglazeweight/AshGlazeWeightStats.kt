package io.legado.app.core.host.ashglazeweight

import kotlin.math.max

// Stats 对评分报告做二次聚合：分数离散度、两段贡献均值、两套方案下 TopK 的重合度。
// 为什么算方案重合度：选样决策前要看两套口径结论是否一致；重合低说明样间发色与成色互有取舍，
// 需要人工复核而不是直接采信单一方案。
// 适用条件：输入为 Host.rank 的产物；纯函数，重复调用结果一致。

/** 报告级聚合结果。 */
data class AshGlazeWeightStatsSummary(
    val validCount: Int,
    val invalidCount: Int,
    val scoreSpread: Double,
    val meanColorShare: Double,
    val meanYieldShare: Double,
    val topKSize: Int
)

/** 排序聚合器。 */
class AshGlazeWeightStats {

    /** 汇总单份报告；空报告返回全零摘要，不抛异常、不除零。 */
    fun summarize(report: AshGlazeWeightReport): AshGlazeWeightStatsSummary {
        val scores = report.scores
        if (scores.isEmpty()) {
            return AshGlazeWeightStatsSummary(0, report.invalidCount, 0.0, 0.0, 0.0, 0)
        }
        val lo = scores.minOf { it.totalScore }
        val hi = scores.maxOf { it.totalScore }
        return AshGlazeWeightStatsSummary(
            validCount = scores.size,
            invalidCount = report.invalidCount,
            scoreSpread = round2(hi - lo),
            meanColorShare = round2(scores.map { it.colorShare }.average()),
            meanYieldShare = round2(scores.map { it.yieldShare }.average()),
            topKSize = report.topK.size
        )
    }

    /**
     * 两套方案 TopK 重合数：按样编号取交集。
     * 为什么按编号而不是名次：两方案权重不同，同名样名次可能互换，重合看“是否都入选”更贴决策。
     */
    fun topKOverlap(first: AshGlazeWeightReport, second: AshGlazeWeightReport): Int {
        val a = first.topK.map { it.sampleId }.toSet()
        val b = second.topK.map { it.sampleId }.toSet()
        return a.intersect(b).size
    }

    /** 方案间名次差：同名样在两份报告中的名次绝对差之和；未上榜样按合法样总数之后计。 */
    fun rankDrift(first: AshGlazeWeightReport, second: AshGlazeWeightReport): Int {
        val firstRank = first.scores.associate { it.sampleId to it.rank }
        val secondRank = second.scores.associate { it.sampleId to it.rank }
        val fallback = max(first.scores.size, second.scores.size) + 1
        var drift = 0
        for (id in firstRank.keys) {
            val r1 = firstRank.getValue(id)
            val r2 = secondRank[id] ?: fallback
            drift += kotlin.math.abs(r1 - r2)
        }
        return drift
    }

    /** 榜尾样计数：总分低于阈值（默认 0.3）的合法样数，供筛除参考。 */
    fun weakSampleCount(report: AshGlazeWeightReport, threshold: Double = 0.3): Int {
        return report.scores.count { it.totalScore < threshold }
    }

    /** 四档评级计数；键集合固定四档，缺档记 0，评级口径来自 Host.gradeOf。 */
    fun gradeDistribution(report: AshGlazeWeightReport): Map<AshGlazeGrade, Int> {
        val host = AshGlazeWeightHost()
        return AshGlazeGrade.values().associateWith { grade ->
            report.scores.count { host.gradeOf(it.totalScore) == grade }
        }
    }

    /** 合法样平均总分；空报告返回 0。 */
    fun meanScore(report: AshGlazeWeightReport): Double {
        if (report.scores.isEmpty()) return 0.0
        return round2(report.scores.map { it.totalScore }.average())
    }

    /** 两套方案榜首是否一致；任一报告为空记不一致。 */
    fun winnerAgrees(first: AshGlazeWeightReport, second: AshGlazeWeightReport): Boolean {
        val a = first.topK.firstOrNull()?.sampleId ?: return false
        val b = second.topK.firstOrNull()?.sampleId ?: return false
        return a == b
    }

    /**
     * 贴身挑战者：总分与榜首差距在阈值（默认 0.05）以内的样片。
     * 为什么单列：榜首微弱领先时，换一批窑况就可能易主，备选样要提前标出。
     */
    fun challengers(report: AshGlazeWeightReport, threshold: Double = 0.05): List<AshGlazeWeightScore> {
        if (report.scores.isEmpty()) return emptyList()
        val top = report.scores.maxOf { it.totalScore }
        return report.scores.filter { top - it.totalScore <= threshold }
    }

    /** 呈色段占比偏离方案权重的均值：偏离大说明样间两维发展不均衡，需人工复核。 */
    fun shareBalanceDeviation(report: AshGlazeWeightReport, scheme: WeightScheme): Double {
        if (report.scores.isEmpty()) return 0.0
        val deviations = report.scores.map {
            kotlin.math.abs(it.colorShare - scheme.colorWeight)
        }
        return round2(deviations.average())
    }

    /** A 档占比：优选样在合法样中的比例；空报告返回 0。 */
    fun gradeARatio(report: AshGlazeWeightReport): Double {
        if (report.scores.isEmpty()) return 0.0
        val host = AshGlazeWeightHost()
        val aCount = report.scores.count { host.gradeOf(it.totalScore) == AshGlazeGrade.A }
        return round2(aCount.toDouble() / report.scores.size)
    }

    /** 推荐入选计数：A / B 档合计；与 Host.eligibleSamples 口径一致。 */
    fun recommendedCount(report: AshGlazeWeightReport): Int {
        val host = AshGlazeWeightHost()
        return report.scores.count {
            val grade = host.gradeOf(it.totalScore)
            grade == AshGlazeGrade.A || grade == AshGlazeGrade.B
        }
    }

    /** 榜首与榜尾分差：衡量整批评样拉开程度；不足两个样返回 0。 */
    fun leaderFollowerGap(report: AshGlazeWeightReport): Double {
        if (report.scores.size <= 1) return 0.0
        val leader = report.scores.maxOf { it.totalScore }
        val follower = report.scores.minOf { it.totalScore }
        return round2(leader - follower)
    }

    /** 非法样占比：剔除出榜的样片占原始提交比例；空报告返回 0。 */
    fun invalidRatio(report: AshGlazeWeightReport): Double {
        val total = report.scores.size + report.invalidCount
        if (total == 0) return 0.0
        return round2(report.invalidCount.toDouble() / total)
    }

    private fun round2(value: Double): Double {
        return kotlin.math.round(value * 100.0) / 100.0
    }
}
