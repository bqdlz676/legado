package io.legado.app.core.host.yieldspringweight

/**
 * 排序报告汇总：分数离散度、平均回弹与平均耗绳，供判断候选池是否分化。
 * 为什么只统计报告内已排序条目：被 TopK 截断的条目不参与均值，口径与展示口径一致。
 */
data class YieldSpringWeightSummary(
    val entryCount: Int,
    val avgScore: Double,
    val maxScore: Double,
    val minScore: Double,
    val scoreSpread: Double,
    val avgResilience: Double,
    val avgUsage: Double,
    val avgResilienceShare: Double
) {
    companion object {
        /** 空报告兜底：各统计量为 0.0，entryCount 为 0。 */
        val EMPTY = YieldSpringWeightSummary(
            entryCount = 0,
            avgScore = 0.0,
            maxScore = 0.0,
            minScore = 0.0,
            scoreSpread = 0.0,
            avgResilience = 0.0,
            avgUsage = 0.0,
            avgResilienceShare = 0.0
        )
    }
}

/**
 * 权重排序统计器：对 [YieldSpringWeightReport] 的条目做聚合。
 * 适用条件：条目已由 Host 打分排序；本类不重新加权。
 */
class YieldSpringStats {

    /** 汇总入口；空报告直接回 [YieldSpringWeightSummary.EMPTY]，均值分母先判空。 */
    fun summarize(report: YieldSpringWeightReport): YieldSpringWeightSummary {
        val entries = report.entries
        if (entries.isEmpty()) {
            return YieldSpringWeightSummary.EMPTY
        }

        val count = entries.size
        val avgScore = entries.sumOf { it.score } / count
        val maxScore = entries.maxOf { it.score }
        val minScore = entries.minOf { it.score }

        // 分数极差：最大减最小；极差小说明候选池同质化，选哪条差别不大。
        val spread = maxScore - minScore
        val avgResilience = entries.sumOf { it.resilience } / count
        val avgUsage = entries.sumOf { it.ropeUsage } / count
        val avgResilienceShare = entries.sumOf { it.resilienceShare } / count

        return YieldSpringWeightSummary(
            entryCount = count,
            avgScore = avgScore,
            maxScore = maxScore,
            minScore = minScore,
            scoreSpread = spread,
            avgResilience = avgResilience,
            avgUsage = avgUsage,
            avgResilienceShare = avgResilienceShare
        )
    }

    /** 两段贡献的均值对：平均回弹段、平均省绳段，用于看分数主要由哪一段撑起。 */
    fun averageParts(report: YieldSpringWeightReport): Pair<Double, Double> {
        val entries = report.entries
        if (entries.isEmpty()) {
            return 0.0 to 0.0
        }
        val avgResiliencePart = entries.sumOf { it.resiliencePart } / entries.size
        val avgRopePart = entries.sumOf { it.ropePart } / entries.size
        return avgResiliencePart to avgRopePart
    }

    /** 榜首条目 id；空报告回空串，不抛异常。 */
    fun topEntryId(report: YieldSpringWeightReport): String {
        return report.entries.firstOrNull()?.id.orEmpty()
    }

    /** 榜尾条目 id；空报告回空串，不抛异常。 */
    fun bottomEntryId(report: YieldSpringWeightReport): String {
        return report.entries.lastOrNull()?.id.orEmpty()
    }

    /**
     * 候选池是否同质化：分数极差低于 0.05 视为同质化，几条蒲团打分拉不开差距。
     * 阈值取经验值：在 0~1 综合分量纲下，0.05 以内用户难以感知差别。
     */
    fun isHomogeneous(report: YieldSpringWeightReport): Boolean {
        val summary = summarize(report)
        return summary.entryCount > 1 && summary.scoreSpread < 0.05
    }

    /** 平均省绳得分：条目 ropeScore 的均值，越高说明整批料越省绳；空报告回 0.0。 */
    fun averageRopeScore(report: YieldSpringWeightReport): Double {
        val entries = report.entries
        if (entries.isEmpty()) {
            return 0.0
        }
        return entries.sumOf { it.ropeScore } / entries.size
    }

    /** 回弹主导条目数：回弹段占比不低于一半的条目，看分数主要靠回弹撑起的有几条。 */
    fun resilienceLeadsCount(report: YieldSpringWeightReport): Int {
        return report.entries.count { it.resilienceShare >= 0.5 }
    }

    /**
     * 并列条数：相邻两条综合分相等即记一次并列。
     * 为什么数相邻并列：排序后并列必然相邻，只扫一遍相邻对即可，不必两两全比。
     */
    fun tieCount(report: YieldSpringWeightReport): Int {
        val entries = report.entries
        var ties = 0
        for (i in 1 until entries.size) {
            if (entries[i].score == entries[i - 1].score) {
                ties += 1
            }
        }
        return ties
    }

    /** 省绳主导条目数：与回弹主导互补，便于看成本端在排序中的分量。 */
    fun ropeLeadsCount(report: YieldSpringWeightReport): Int {
        return report.entries.count { it.ropeShare >= 0.5 }
    }

    /** 耗绳最省的条目 id；空报告回空串。省绳只看原始用量，不看综合分。 */
    fun mostEconomicalId(report: YieldSpringWeightReport): String {
        return report.entries.minByOrNull { it.ropeUsage }?.id.orEmpty()
    }

    /** 最低回弹系数：找池子里回弹最差的一条，兜底排序时不遗漏短板；空报告回 0.0。 */
    fun minResilience(report: YieldSpringWeightReport): Double {
        return report.entries.minOfOrNull { it.resilience } ?: 0.0
    }

    /** 高回弹条目数：回弹系数不低于 0.8 的条目，便于看池子里的好料占比。 */
    fun highResilienceCount(report: YieldSpringWeightReport): Int {
        return report.entries.count { it.resilience >= 0.8 }
    }

    /**
     * 两套方案榜首是否一致：一致说明权重倾斜没改变首选，不一致说明排序对权重敏感。
     * 候选池为空时返回 false，避免把空池误判成“一致”。
     */
    fun topOneAgrees(compare: Map<YieldSpringScheme, String>): Boolean {
        val first = compare[YieldSpringScheme.BALANCED].orEmpty()
        val second = compare[YieldSpringScheme.RESILIENCE_FIRST].orEmpty()
        return first.isNotEmpty() && first == second
    }
}
