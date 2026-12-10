package io.legado.app.core.host.bamboodigitweight

/** 排序批次台账：候选规模、TopK 规模、均分、两段占比、并列与原始指标均值。 */
data class WeightStats(
    val validCount: Int,
    val candidateCount: Int,
    val topKCount: Int,
    val averageScore: Double,
    val averageRodShare: Double,
    val averageSpanShare: Double,
    val averageRodUse: Double,
    val averageSpan: Double,
    val tieCount: Int,
    val schemeKey: String
)

/** 汇总主机：空批返回零值台账；只统计 ok 结果，不抛异常、不给 null。 */
class BamboodigitweightStats {

    private val host = BamboodigitweightHost()

    /** 汇总入口：取最后一条 ok 结果为主表，空批给零值。 */
    fun summarize(results: List<WeightResult>): WeightStats {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) {
            return WeightStats(
                validCount = 0,
                candidateCount = 0,
                topKCount = 0,
                averageScore = 0.0,
                averageRodShare = 0.0,
                averageSpanShare = 0.0,
                averageRodUse = 0.0,
                averageSpan = 0.0,
                tieCount = 0,
                schemeKey = ""
            )
        }
        val latest = valid.last()
        val plans = latest.plans
        val avgScore = plans.map { it.score }.average()
        val avgRod = plans.map { it.rodShare }.average()
        val avgSpanShare = plans.map { it.spanShare }.average()
        val avgRodUse = plans.map { it.rodUse }.average()
        val avgSpanLen = plans.map { it.span }.average()
        val ties = countTies(plans)
        return WeightStats(
            validCount = valid.size,
            candidateCount = plans.size,
            topKCount = latest.topK.size,
            averageScore = avgScore,
            averageRodShare = avgRod,
            averageSpanShare = avgSpanShare,
            averageRodUse = avgRodUse,
            averageSpan = avgSpanLen,
            tieCount = ties,
            schemeKey = latest.schemeKey
        )
    }

    /** 并列条数：相邻名次总分差在容差内记一对，避免重复计同一并列。 */
    private fun countTies(plans: List<ScoredPlan>): Int {
        if (plans.size < 2) return 0
        var ties = 0
        for (i in 1 until plans.size) {
            if (host.isTie(plans[i - 1], plans[i])) ties += 1
        }
        return ties
    }

    /** TopK 名次区间：首名到末名，供界面标注排序范围。 */
    fun rankRange(topK: List<ScoredPlan>): Pair<Int, Int> {
        if (topK.isEmpty()) return 0 to 0
        return topK.first().rank to topK.last().rank
    }

    /** 占比平衡性：用筹段与摆幅段占比之差的绝对值，越小说明两段越均衡。 */
    fun shareBias(plan: ScoredPlan): Double =
        kotlin.math.abs(plan.rodShare - plan.spanShare)

    /** TopK 用筹均值：供省筹方案对照；空表回零。 */
    fun topKAverageRodUse(topK: List<ScoredPlan>): Double =
        topK.map { it.rodUse }.average()

    /** TopK 摆幅均值：供省位方案对照；空表回零。 */
    fun topKAverageSpan(topK: List<ScoredPlan>): Double =
        topK.map { it.span }.average()

    /** 覆盖率：TopK 占全量方案之比，空批回零。 */
    fun topKCoverage(stats: WeightStats): Double {
        if (stats.candidateCount == 0) return 0.0
        return stats.topKCount.toDouble() / stats.candidateCount.toDouble()
    }
}
