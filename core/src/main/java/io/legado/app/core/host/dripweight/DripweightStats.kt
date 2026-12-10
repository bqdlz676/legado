package io.legado.app.core.host.dripweight

/**
 * 双权重排序批量汇总。
 *
 * 为什么均值只取有效台次：无效件评分字段是安全零值，混进均值会拉低整批得分；
 * 占比均值用来观察这批台次总体偏承泪还是偏省锡，同样只在有效件上计算。
 */
data class WeightStats(
    /** 输入台次总数。 */
    val total: Int,
    /** 参与排序的有效台次数。 */
    val rankedCount: Int,
    /** 剔出排序的无效台次数。 */
    val invalidCount: Int,
    /** 本次排序使用的方案名。 */
    val schemeLabel: String,
    /** 有效台次平均得分；无有效件时为 0.0。 */
    val avgScore: Double,
    /** 有效台次平均承泪段占比；无有效件时为 0.0。 */
    val avgDripShare: Double,
    /** 有效台次平均耗锡段占比；无有效件时为 0.0。 */
    val avgTinShare: Double,
    /** 有效台次平均承泪量；无有效件时为 0.0。 */
    val avgDrip: Double,
    /** 有效台次平均耗锡量；无有效件时为 0.0。 */
    val avgTin: Double,
    /** 有效台次最高得分；无有效件时为 0.0。 */
    val bestScore: Double,
    /** 有效台次最低得分；无有效件时为 0.0。 */
    val worstScore: Double,
    /** 平均两段占比差：越接近 0 说明得分来源越均衡；无有效件时为 0.0。 */
    val avgShareImbalance: Double,
    /** 得分跨度：最高与最低得分之差；无有效件时为 0.0。 */
    val scoreSpread: Double,
    /** 有效台次占输入总数的比例；输入为空时为 0.0。 */
    val validRatio: Double,
    /** 方案口径说明文字。 */
    val schemeDescription: String,
    /** 排名首位台次的承泪量；无有效件时为 0.0。 */
    val firstPlaceDrip: Double,
    /** 排名首位台次的耗锡量；无有效件时为 0.0。 */
    val firstPlaceTin: Double,
    /** 排名首位台次的名次；恒为 1，无有效件时为 0。 */
    val firstPlaceRank: Int,
    /** 排名首位台次得分；无有效件时为 0.0。 */
    val firstPlaceScore: Double,
    /** 榜首得分主要来源：承泪 / 耗锡；无有效件时为空串。 */
    val topDominant: String,
    /** 排名首位台次标识；无有效件时为空串。 */
    val topId: String
)

/**
 * 排序结果汇总器。
 * 适用条件：对一次 RankResult 做台账注记；空结果返回全零确定对象，不抛异常。
 */
class DripweightStats {

    /**
     * 汇总排序结果。
     * 占比均值与得分均值口径一致，都只统计 ranked 中的有效台次。
     */
    fun summarize(result: RankResult): WeightStats {
        val ranked = result.ranked
        val avgScore = averageOf(ranked) { it.score }
        val avgDripShare = averageOf(ranked) { it.dripShare }
        val avgTinShare = averageOf(ranked) { it.tinShare }
        val avgDrip = averageOf(ranked) { it.drip }
        val avgTin = averageOf(ranked) { it.tin }

        // 极值与不均衡度只在有效件上取；空集回落 0.0，避免 minOf/maxOf 抛异常。
        val best = if (ranked.isEmpty()) 0.0 else ranked.maxOf { it.score }
        val worst = if (ranked.isEmpty()) 0.0 else ranked.minOf { it.score }
        val imbalance = averageOf(ranked) { kotlin.math.abs(it.dripShare - it.tinShare) }

        val scoreSpread = best - worst
        val validRatio = if (result.total > 0) ranked.size.toDouble() / result.total else 0.0
        val top = ranked.firstOrNull()
        val topId = top?.id ?: ""
        val firstDrip = top?.drip ?: 0.0
        val firstTin = top?.tin ?: 0.0
        val firstRank = top?.rank ?: 0
        val firstScore = top?.score ?: 0.0
        val topDominant = when {
            top == null -> ""
            top.dripShare > top.tinShare -> "承泪"
            else -> "耗锡"
        }

        return WeightStats(
            total = result.total,
            rankedCount = ranked.size,
            invalidCount = result.invalidCount,
            schemeLabel = result.scheme.label,
            avgScore = avgScore,
            avgDripShare = avgDripShare,
            avgTinShare = avgTinShare,
            avgDrip = avgDrip,
            avgTin = avgTin,
            bestScore = best,
            worstScore = worst,
            avgShareImbalance = imbalance,
            scoreSpread = scoreSpread,
            validRatio = validRatio,
            schemeDescription = result.schemeDescription,
            firstPlaceDrip = firstDrip,
            firstPlaceTin = firstTin,
            firstPlaceRank = firstRank,
            firstPlaceScore = firstScore,
            topDominant = topDominant,
            topId = topId
        )
    }

    /** 对有效台次取某字段算术平均；空集返回 0.0，避免除零。 */
    private fun averageOf(ranked: List<ScoredItem>, selector: (ScoredItem) -> Double): Double {
        if (ranked.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (item in ranked) {
            sum += selector(item)
        }
        return sum / ranked.size
    }
}
