package io.legado.app.core.host.limepitweight

// Stats 层：对排名结果做分数与贡献结构汇总，不改写排名。
// 均值先判空表；占比均值只在已排名样本上计算，拒收样本不计入。

/** 一次排序结果的汇总视图。 */
data class WeightSummary(
    val schemeLabel: String,
    val totalInput: Int,
    val acceptedCount: Int,
    val rejectedCount: Int,
    val avgScore: Double,
    val topId: String,
    val avgYieldShare: Double,
    val avgLaborShare: Double,
    val highScoreCount: Int,
    val midScoreCount: Int,
    val lowScoreCount: Int
)

/** 汇总器；无状态，可重复调用。 */
class WeightStats {

    private val host = WeightHost()

    /** 空结果汇总：全部落零，top 留空串，返回确定对象。 */
    fun empty(scheme: WeightScheme): WeightSummary = WeightSummary(
        scheme.label, 0, 0, 0, 0.0, "", 0.0, 0.0, 0, 0, 0
    )

    /** 汇总一次排序：均分、榜首、两段占比均值与分数分档一并给出。 */
    fun summarize(result: WeightRankResult): WeightSummary {
        if (result.accepted.isEmpty()) {
            return empty(result.scheme).copy(totalInput = result.totalInput, rejectedCount = result.rejected.size)
        }
        val ranked = result.accepted
        val avgScore = average(ranked.map { it.score })
        val top = ranked.firstOrNull()?.id ?: ""
        val avgYShare = average(ranked.map { it.yieldShare })
        val avgLShare = average(ranked.map { it.laborShare })
        val high = ranked.count { scoreBand(it.score) == "高" }
        val mid = ranked.count { scoreBand(it.score) == "中" }
        val low = ranked.count { scoreBand(it.score) == "低" }
        return WeightSummary(
            result.scheme.label,
            result.totalInput,
            ranked.size,
            result.rejected.size,
            avgScore,
            top,
            avgYShare,
            avgLShare,
            high,
            mid,
            low
        )
    }

    /** 分数分档：0.66 以上为高，0.33–0.66 为中，其余为低；阈值对应三分位经验口径。 */
    fun scoreBand(score: Double): String = when {
        !score.isFinite() -> "低"
        score >= 0.66 -> "高"
        score >= 0.33 -> "中"
        else -> "低"
    }

    /** 两套方案对照摘要：返回均衡与成革优先各自的榜首与名次变动条数。 */
    fun schemeComparison(items: List<WeightItem>): Map<String, Any> {
        val balanced = host.rank(items, WeightScheme.BALANCED, Int.MAX_VALUE)
        val yieldFirst = host.rank(items, WeightScheme.YIELD_FIRST, Int.MAX_VALUE)
        val flips = host.rankFlipCount(items, WeightScheme.BALANCED, WeightScheme.YIELD_FIRST)
        return mapOf(
            "均衡榜首" to (balanced.accepted.firstOrNull()?.id ?: ""),
            "成革优先榜首" to (yieldFirst.accepted.firstOrNull()?.id ?: ""),
            "名次变动条数" to flips
        )
    }

    /** 贡献结构对照：成革段占比均值与工时段占比均值之差，正数表示看出革量。 */
    fun contributionGap(result: WeightRankResult): Double {
        if (result.accepted.isEmpty()) return 0.0
        val avgY = average(result.accepted.map { it.yieldShare })
        val avgL = average(result.accepted.map { it.laborShare })
        return avgY - avgL
    }

    /** 拒收原因分布：委托 Host 归组，Stats 只做只读汇总。 */
    fun rejectedTally(result: WeightRankResult): Map<WeightCode, Int> =
        host.rejectedTally(result)

    /** 均分工具：空表回落 0.0；逐项再判有限，避免坏分污染。 */
    private fun average(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val finite = values.filter { it.isFinite() }
        if (finite.isEmpty()) return 0.0
        return finite.sum() / finite.size
    }

    /** 分数合计：供与均分 × 条数交叉核对。 */
    fun totalScore(result: WeightRankResult): Double =
        result.accepted.sumOf { it.score }
}
