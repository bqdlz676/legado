package io.legado.app.core.host.heatspreadweight

import io.legado.app.core.host.heatspreadweight.HeatSpreadWeightHost.SCHEME_BALANCED
import io.legado.app.core.host.heatspreadweight.HeatSpreadWeightHost.SCHEME_IRON_SAVING

/**
 * 双权重排序批量统计：汇总参评条目、淘汰条目与评分水平。
 *
 * 为什么淘汰数由原始条目与上榜条目相减得到：Host 剔除非法条目时
 * 不逐条回传原因，统计侧用差值兜底，保证料单总数对得上。
 * 适用条件：入参可为空；空列表返回零值统计，不抛异常。
 */
data class HeatSpreadWeightStats(
    val totalCount: Int,            // 原始条目总数
    val validCount: Int,            // 进入评分的条数
    val invalidCount: Int,          // 被剔除的非法条数
    val averageScore: Double,        // 参评条目平均合成分
    val averageHeatNorm: Double,    // 参评条目平均受热归一化值
    val averageIronSaving: Double,   // 参评条目平均省铁度
    val bestName: String,           // 榜首名号；无参评条目为空串
    val worstName: String,          // 榜尾名号；无参评条目为空串
    val schemeTally: Map<String, Int> // 方案名 → 参评条数
) {
    /** 参评率：0–1；无条目时为 0，避免除零。 */
    val validRatio: Double
        get() = if (totalCount == 0) 0.0 else validCount.toDouble() / totalCount
}

/**
 * 统计装配器：接收原始条目与已评分列表，一次遍历完成汇总。
 */
object HeatSpreadWeightStatsBuilder {

    /**
     * 汇总排序结果。
     * 均值只对已评分条目取；非法条目的原始量不参与均值口径。
     */
    fun build(
        rawItems: List<HeatSpreadWeightItem>,
        scores: List<HeatSpreadWeightScore>
    ): HeatSpreadWeightStats {
        var sumScore = 0.0
        var sumHeat = 0.0
        var sumSaving = 0.0
        val tally = LinkedHashMap<String, Int>()
        var bestName = ""
        var worstName = ""

        for ((index, score) in scores.withIndex()) {
            sumScore += score.score
            sumHeat += score.heatNorm
            sumSaving += score.ironSaving
            tally[score.scheme] = (tally[score.scheme] ?: 0) + 1
            if (index == 0) bestName = score.name
            if (index == scores.size - 1) worstName = score.name
        }

        val n = scores.size
        val average = if (n == 0) 0.0 else sumScore / n
        val averageHeat = if (n == 0) 0.0 else sumHeat / n
        val averageSaving = if (n == 0) 0.0 else sumSaving / n
        return HeatSpreadWeightStats(
            totalCount = rawItems.size,
            validCount = n,
            invalidCount = rawItems.size - n,
            averageScore = average,
            averageHeatNorm = averageHeat,
            averageIronSaving = averageSaving,
            bestName = bestName,
            worstName = worstName,
            schemeTally = tally
        )
    }

    /** 某方案参评条数；方案未出现返回 0。 */
    fun countOf(stats: HeatSpreadWeightStats, scheme: String): Int =
        stats.schemeTally[scheme] ?: 0

    /** 求受热段贡献合计：用于回看批次偏受热还是偏省铁。 */
    fun totalHeatShare(scores: List<HeatSpreadWeightScore>): Double =
        scores.sumOf { it.heatShare }

    /** 求省铁段贡献合计：与受热段合计对照，判断批次用料倾向。 */
    fun totalIronShare(scores: List<HeatSpreadWeightScore>): Double =
        scores.sumOf { it.ironShare }

    /** 批次费铁榜首：耗铁量最高的条目名号，无有效条目返回空串。 */
    fun mostIronHeavy(scores: List<HeatSpreadWeightScore>): String =
        scores.maxByOrNull { it.ironConsumption }?.name ?: ""

    /** 受热主导条目数：贡献占比过半的釜品计数。 */
    fun countHeatDominant(scores: List<HeatSpreadWeightScore>): Int =
        scores.count { it.isHeatDominant }

    /** 省铁主导条目数：与受热主导口径互补，两项之和不超过总数。 */
    fun countIronDominant(scores: List<HeatSpreadWeightScore>): Int =
        scores.count { it.isIronDominant }

    /** 参评条目平均受热面积：供批次受热水平对照。 */
    fun averageArea(scores: List<HeatSpreadWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.sumOf { it.heatedArea } / scores.size
    }

    /** 参评条目耗铁总量：料单备铁口径，只计已评分条目。 */
    fun totalIron(scores: List<HeatSpreadWeightScore>): Double =
        scores.sumOf { it.ironConsumption }

    /** 参评条目平均耗铁量：与总耗铁互补，供单釜用料对照。 */
    fun averageIron(scores: List<HeatSpreadWeightScore>): Double {
        if (scores.isEmpty()) return 0.0
        return scores.sumOf { it.ironConsumption } / scores.size
    }

    /** 均衡方案参评条数：与省铁方案条数对照看批次选用倾向。 */
    fun countBalanced(stats: HeatSpreadWeightStats): Int =
        countOf(stats, SCHEME_BALANCED)

    /** 省铁优先方案参评条数：口径与均衡计数一致。 */
    fun countSaving(stats: HeatSpreadWeightStats): Int =
        countOf(stats, SCHEME_IRON_SAVING)

    /** 主导倾向差：受热主导数减负铁主导数，正值偏受热，负值偏省铁。 */
    fun dominantGap(scores: List<HeatSpreadWeightScore>): Int =
        countHeatDominant(scores) - countIronDominant(scores)

    /** 全量名号清单：按评分顺序落名，供明细页逐行展示。 */
    fun allNames(scores: List<HeatSpreadWeightScore>): List<String> =
        scores.map { it.name }

    /** 名号是否唯一：重名会干扰名次对照，重复时返回 false。 */
    fun hasUniqueNames(scores: List<HeatSpreadWeightScore>): Boolean =
        scores.map { it.name }.toSet().size == scores.size

    /** 榜首条目：评分顺序第一条；空列表返回 null，由调用方判空。 */
    fun best(scores: List<HeatSpreadWeightScore>): HeatSpreadWeightScore? =
        scores.firstOrNull()

    /** 参评条目数：与 stats.validCount 同口径，供明细页直接取。 */
    fun count(scores: List<HeatSpreadWeightScore>): Int = scores.size
}
