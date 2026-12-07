package io.legado.app.core.host.tilemoldweight

/**
 * 双权重方案批次对比统计：分别跑两套方案，比较均分、榜首、贡献段与 TopK 重合度。
 * 设计约束：空数据集返回全零确定对象；两套方案共用同一份合法候选，保证可比。
 */

/**
 * 方案对比结果。
 * @param balancedAvg 均衡方案合法件平均分；@param outputAvg 重产量方案合法件平均分。
 * @param winner 均分较高的方案 code；并列记 balanced；无合法件记 none。
 * @param balancedTop 均衡方案榜首 id；@param outputTop 重产量方案榜首 id；无合法件时为 null。
 * @param balancedTierSum 均衡方案层数段总和；@param balancedYieldSum 均衡方案成品率段总和。
 * @param outputTierSum 重产量方案层数段总和；@param outputYieldSum 重产量方案成品率段总和。
 * @param winnerMargin 两套方案均分之差；并列记零。@param topOverlap 两方案 TopK 重合件数。
 */
data class WeightComparison(
    val balancedAvg: Double,
    val outputAvg: Double,
    val winner: String,
    val balancedTop: String?,
    val outputTop: String?,
    val balancedTierSum: Double,
    val balancedYieldSum: Double,
    val outputTierSum: Double,
    val outputYieldSum: Double,
    val winnerMargin: Double,
    val topOverlap: Int
)

/**
 * 对比计算器：无状态，每次独立排序两套方案。
 */
class TilemoldWeightStatsCalculator {

    /** 默认比对的 TopK 名次：取前三，观察两套方案头部重合度。 */
    private val defaultK: Int = 3

    /**
     * 对比入口：先复用 Host 跑两套方案，再聚合均分、段和、榜首与重合度。
     * 为什么复用 Host：归一化、剔除口径必须与正式排序一致，不在统计层另立规则。
     */
    fun compare(slots: List<KilnSlot>): WeightComparison {
        val host = TilemoldWeightHost()

        val balanced = host.rank(slots, WeightScheme.BALANCED, Int.MAX_VALUE)
        val output = host.rank(slots, WeightScheme.OUTPUT_FIRST, Int.MAX_VALUE)

        // 空榜兜底：均分零、段和零、榜首 null、winner 记 none、重合度零。
        if (balanced.all.isEmpty()) {
            return WeightComparison(0.0, 0.0, "none", null, null, 0.0, 0.0, 0.0, 0.0, 0.0, 0)
        }

        val balancedAvg = average(balanced.all)
        val outputAvg = average(output.all)
        val balancedTier = balanced.all.sumOf { it.tierSegment }
        val balancedYield = balanced.all.sumOf { it.yieldSegment }
        val outputTier = output.all.sumOf { it.tierSegment }
        val outputYield = output.all.sumOf { it.yieldSegment }

        // 并列时归均衡方案，避免两套方案互抢榜首结论；分差取绝对值。
        val winner = when {
            outputAvg > balancedAvg -> WeightScheme.OUTPUT_FIRST.code
            else -> WeightScheme.BALANCED.code
        }
        val margin = kotlin.math.abs(outputAvg - balancedAvg)

        // TopK 重合：两套方案前 K 名 id 交集大小；K 超过榜单长度时按实际长度取。
        val overlap = topOverlap(balanced.topKIds(defaultK), output.topKIds(defaultK))

        return WeightComparison(
            balancedAvg = balancedAvg,
            outputAvg = outputAvg,
            winner = winner,
            balancedTop = balanced.all.firstOrNull()?.id,
            outputTop = output.all.firstOrNull()?.id,
            balancedTierSum = balancedTier,
            balancedYieldSum = balancedYield,
            outputTierSum = outputTier,
            outputYieldSum = outputYield,
            winnerMargin = margin,
            topOverlap = overlap
        )
    }

    /** 平均分：以合法得分数为分母；列表为空时返回零，避免除零。 */
    private fun average(scores: List<SlotScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.sumOf { it.total } / scores.size
    }

    /**
     * 汇总某方案下的贡献段占比：层数段总和占总分总和的比例。
     * 适用条件：判断本批排序更吃层数还是更吃成品率；无总分时返回零。
     */
    fun tierShare(slots: List<KilnSlot>, scheme: WeightScheme): Double {
        val host = TilemoldWeightHost()
        val result = host.rank(slots, scheme, Int.MAX_VALUE)
        val tierSum = result.all.sumOf { it.tierSegment }
        val totalSum = result.all.sumOf { it.total }
        return if (totalSum > 0.0) tierSum / totalSum else 0.0
    }

    /** 取榜单前 K 名 id 列表；K 非正时返回空列表。 */
    private fun RankResult.topKIds(k: Int): List<String> {
        if (k <= 0) return emptyList()
        return all.take(k).map { it.id }
    }

    /** 两列 id 交集大小；重复 id 按集合口径去重后计一次。 */
    private fun topOverlap(a: List<String>, b: List<String>): Int {
        return a.toSet().intersect(b.toSet()).size
    }

    /**
     * TopK 重合率：重合件数占比对榜长度（默认前三）之比；无榜首记零。
     * 适用条件：判断两套方案头部结论是否稳定；重合率低说明方案选择影响大。
     */
    fun overlapRate(comparison: WeightComparison): Double {
        if (comparison.balancedTop == null) return 0.0
        return comparison.topOverlap.toDouble() / defaultK
    }

    /** 两套方案榜首是否一致；任一榜为空记为否。 */
    fun leadersConsistent(comparison: WeightComparison): Boolean {
        return comparison.balancedTop != null &&
            comparison.balancedTop == comparison.outputTop
    }

    /** 重产量方案相对均衡方案的层数段占比差；正值表示重产量更吃层数。 */
    fun tierShareDelta(slots: List<KilnSlot>): Double {
        val balanced = tierShare(slots, WeightScheme.BALANCED)
        val output = tierShare(slots, WeightScheme.OUTPUT_FIRST)
        return output - balanced
    }

    /** 胜出方案中文标签；无合法件记“未定”。 */
    fun winnerLabel(comparison: WeightComparison): String {
        return WeightScheme.byCode(comparison.winner)?.label ?: "未定"
    }

    /** 两套方案层数段总和对照：先均衡后重产量，供批次结构注记。 */
    fun tierSegmentTotals(comparison: WeightComparison): Pair<Double, Double> {
        return comparison.balancedTierSum to comparison.outputTierSum
    }

    /** 两套方案成品率段总和对照：先均衡后重产量。 */
    fun yieldSegmentTotals(comparison: WeightComparison): Pair<Double, Double> {
        return comparison.balancedYieldSum to comparison.outputYieldSum
    }
}
