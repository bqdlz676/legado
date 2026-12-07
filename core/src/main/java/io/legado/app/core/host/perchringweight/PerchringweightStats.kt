package io.legado.app.core.host.perchringweight

/**
 * 排序结果汇总（perchringweight）。
 * 看榜单整体水平、两段贡献占比，以及两套方案榜首是否换位。
 */

/**
 * 单方案榜单汇总。空榜计数为零、均值为零，确定非空。
 */
data class PerchringweightWeightSummary(
    val validCount: Int,
    val invalidCount: Int,
    val avgScore: Double,
    val bestScore: Double,
    val worstScore: Double,
    val avgVolumeShare: Double,
    val avgConsumeShare: Double,
    val avgConsumePerVolume: Double,
    val winnerId: String,
    val winnerVolume: Double,
    val winnerConsume: Double,
    /** 得分跨度：榜首减榜尾，看一批笼品差距大小。 */
    val scoreSpread: Double
)

/** 两套方案对照结果。 */
data class PerchringweightSchemeComparison(
    val balancedWinnerId: String,
    val savingWinnerId: String,
    /** 榜首是否因换方案而换位。 */
    val winnerSwapped: Boolean
)

/** 汇总计算器：纯函数。 */
object PerchringweightStats {

    /** 汇总单方案榜单；空榜返回全零摘要，不除零。 */
    fun summarize(result: PerchringweightTopKResult): PerchringweightWeightSummary {
        val list = result.ranked
        val size = list.size
        val avgScore = if (size == 0) 0.0 else list.sumOf { it.score } / size
        val bestScore = list.maxOfOrNull { it.score } ?: 0.0
        val worstScore = list.minOfOrNull { it.score } ?: 0.0
        val avgVShare = if (size == 0) 0.0 else list.sumOf { it.volumeShare } / size
        val avgCShare = if (size == 0) 0.0 else list.sumOf { it.consumeShare } / size
        val consumePerVolume = list.map { it.item }.filter { it.volume > 0.0 }
            .let { valid ->
                if (valid.isEmpty()) 0.0
                else valid.sumOf { it.barTotal * it.barLength } / valid.sumOf { it.volume }
            }
        val winner = list.firstOrNull()
        val winnerConsume = winner?.let { it.item.barTotal * it.item.barLength } ?: 0.0
        return PerchringweightWeightSummary(
            validCount = result.validCount,
            invalidCount = result.invalidCount,
            avgScore = avgScore,
            bestScore = bestScore,
            worstScore = worstScore,
            avgVolumeShare = avgVShare,
            avgConsumeShare = avgCShare,
            avgConsumePerVolume = consumePerVolume,
            winnerId = winner?.item?.id ?: "",
            winnerVolume = winner?.item?.volume ?: 0.0,
            winnerConsume = winnerConsume,
            scoreSpread = bestScore - worstScore
        )
    }

    /**
     * 两套方案对照：同批候选分别按均衡与省条优先排序，比较榜首。
     * 换位说明排序结论对权重敏感，品评时需注明所用方案。
     */
    fun compare(host: PerchringweightHost, items: List<PerchringweightItem>, k: Int): PerchringweightSchemeComparison {
        val balanced = host.rank(items, PerchringweightScheme.BALANCED, k)
        val saving = host.rank(items, PerchringweightScheme.BAR_SAVING, k)
        val bWinner = balanced.ranked.firstOrNull()?.item?.id ?: ""
        val sWinner = saving.ranked.firstOrNull()?.item?.id ?: ""
        return PerchringweightSchemeComparison(
            balancedWinnerId = bWinner,
            savingWinnerId = sWinner,
            winnerSwapped = bWinner.isNotEmpty() && bWinner != sWinner
        )
    }

    /** 榜单前 N 编号；N 大于榜长时取全部。 */
    fun topIds(result: PerchringweightTopKResult, n: Int): List<String> =
        result.ranked.take(n.coerceAtMost(result.ranked.size)).map { it.item.id }

    /** 榜单平均耗条长度；空榜记 0。 */
    fun averageConsume(result: PerchringweightTopKResult): Double {
        val list = result.ranked
        if (list.isEmpty()) return 0.0
        return list.sumOf { it.item.barTotal * it.item.barLength } / list.size
    }

    /** 榜单中耗条最少的一件；空榜返回 null。 */
    fun lowestConsume(result: PerchringweightTopKResult): PerchringweightRanked? =
        result.ranked.minByOrNull { it.item.barTotal * it.item.barLength }

    /** 两套方案各自榜首编号，便于并排对照存档。 */
    fun schemeWinnerMap(host: PerchringweightHost, items: List<PerchringweightItem>, k: Int): Map<String, String> {
        val balanced = host.rank(items, PerchringweightScheme.BALANCED, k)
        val saving = host.rank(items, PerchringweightScheme.BAR_SAVING, k)
        return mapOf(
            PerchringweightScheme.BALANCED.key to (balanced.ranked.firstOrNull()?.item?.id ?: ""),
            PerchringweightScheme.BAR_SAVING.key to (saving.ranked.firstOrNull()?.item?.id ?: "")
        )
    }

    /** 榜单平均体积；空榜记 0。 */
    fun averageVolume(result: PerchringweightTopKResult): Double {
        val list = result.ranked
        return if (list.isEmpty()) 0.0 else list.sumOf { it.item.volume } / list.size
    }

    /**
     * 榜首省条比：榜首耗条 / 榜单平均耗条；小于 1 表示榜首比平均省料。
     * 平均耗条为零时记 1，不除零。
     */
    fun winnerSavingRatio(result: PerchringweightTopKResult): Double {
        val avg = averageConsume(result)
        val winner = result.ranked.firstOrNull() ?: return 1.0
        val winnerConsume = winner.item.barTotal * winner.item.barLength
        return if (avg <= 0.0) 1.0 else winnerConsume / avg
    }
}
