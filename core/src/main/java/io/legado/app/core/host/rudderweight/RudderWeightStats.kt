package io.legado.app.core.host.rudderweight

/**
 * 排序结果汇总：对一批得分条目做榜首、次席、均值、中位与分差统计。
 * 适用条件：只统计已产出的 [RudderWeightScore]；空表返回全零快照，
 * 分差在不足两条时记零，中位在偶数条时取中间两值的平均。
 */
data class RudderWeightStatsSnapshot(
    val cohortSize: Int,
    val schemeCode: String,
    val topId: String,
    val topScore: Double,
    val runnerUpScore: Double,
    val averageScore: Double,
    val medianScore: Double,
    val scoreSpread: Double,
    val aboveAverageCount: Int,
    val thrustShareTotal: Double,
    val stabilityShareTotal: Double
)

/** 累加器：喂入排序后的得分表即可；不自行重排，保持主机给定的名次。 */
class RudderWeightStats {

    /** 由一批得分直接出快照；入参应为 [RudderWeightHost.rank] 的返回顺序。 */
    fun summarize(
        scores: List<RudderWeightScore>,
        host: RudderWeightHost
    ): RudderWeightStatsSnapshot {
        if (scores.isEmpty()) {
            return RudderWeightStatsSnapshot(
                cohortSize = 0,
                schemeCode = "",
                topId = "",
                topScore = 0.0,
                runnerUpScore = 0.0,
                averageScore = 0.0,
                medianScore = 0.0,
                scoreSpread = 0.0,
                aboveAverageCount = 0,
                thrustShareTotal = 0.0,
                stabilityShareTotal = 0.0
            )
        }
        val top = scores.first()
        val runnerUp = scores.getOrNull(1)
        val avgScore = scores.sumOf { it.totalScore } / scores.size
        val median = medianOf(scores.map { it.totalScore })
        val spread = if (runnerUp == null) 0.0 else top.totalScore - runnerUp.totalScore
        val thrustShareTotal = scores.sumOf { it.thrustSegmentShare }
        val stabShareTotal = scores.sumOf { it.stabilitySegmentShare }
        return RudderWeightStatsSnapshot(
            cohortSize = scores.size,
            schemeCode = top.scheme,
            topId = top.boat.id,
            topScore = top.totalScore,
            runnerUpScore = runnerUp?.totalScore ?: 0.0,
            averageScore = avgScore,
            medianScore = median,
            scoreSpread = spread,
            aboveAverageCount = host.countAboveAverage(scores),
            thrustShareTotal = thrustShareTotal,
            stabilityShareTotal = stabShareTotal
        )
    }

    /** 中位分：先升序排序再取中；偶数条取中间两值平均，避免名次口径歧义。 */
    private fun medianOf(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 空表判定：供调用方在展示层决定是否隐藏榜首卡片。 */
    fun isEmpty(scores: List<RudderWeightScore>): Boolean {
        return scores.isEmpty()
    }

    /** 推进段占比合计：与稳度段合计对照，可看出整批更吃哪一维权重。 */
    fun shareTotals(scores: List<RudderWeightScore>): Pair<Double, Double> {
        val thrust = scores.sumOf { it.thrustSegmentShare }
        val stab = scores.sumOf { it.stabilitySegmentShare }
        return thrust to stab
    }

    /** 前 N 名 id 列表：供榜单层只取名次条目，不再重复解析得分。 */
    fun topIds(scores: List<RudderWeightScore>, n: Int): List<String> {
        if (n <= 0) return emptyList()
        return scores.take(n).map { it.boat.id }
    }

    /** 方案标签：空表返回空串，非空按 code 反查枚举标签。 */
    fun schemeLabel(scores: List<RudderWeightScore>, host: RudderWeightHost): String {
        if (scores.isEmpty()) return ""
        return host.schemeLabel(scores.first().scheme)
    }

    /** 推进主导条目数：复用主机判定，避免占比口径两处各写一套。 */
    fun thrustHeavyCount(scores: List<RudderWeightScore>, host: RudderWeightHost): Int {
        return host.thrustHeavyCount(scores)
    }

    /** 分差占均分比例：榜首与次席拉开的相对幅度；均分接近零或不足两条返回零。 */
    fun spreadRatio(scores: List<RudderWeightScore>): Double {
        if (scores.size < 2) return 0.0
        val avg = scores.sumOf { it.totalScore } / scores.size
        if (avg <= 0.0) return 0.0
        val spread = scores.first().totalScore - scores[1].totalScore
        return spread / avg
    }

    /** 前三甲 id：不足三条按实际条数返回。 */
    fun topThreeIds(scores: List<RudderWeightScore>): List<String> {
        return scores.take(3).map { it.boat.id }
    }

    /** 贡献偏向：正号表示推进段合计高于稳度段，负号反之，零表示两段持平。 */
    fun shareBias(scores: List<RudderWeightScore>): Double {
        val (thrust, stab) = shareTotals(scores)
        return thrust - stab
    }

    /** 榜首 id 直取：空表返回空串，避免展示层再取 firstOrNull。 */
    fun topBoatId(scores: List<RudderWeightScore>): String {
        return scores.firstOrNull()?.boat?.id ?: ""
    }

    /** 样本条数直取：与快照 cohortSize 对齐，供列表层直接渲染。 */
    fun cohortSize(scores: List<RudderWeightScore>): Int = scores.size
}
