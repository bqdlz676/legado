package io.legado.app.core.host.strikeweight

/**
 * 双权重排序统计层。
 * 口径：汇总单方案排序结果，并做两方案 TopK 重合度与耗铜对照；
 * 空结果返回零值统计，不抛异常、不出 null。
 * 适用条件：只统计 Host 产出的 Result，不重复做归一与打分。
 */

/** 单方案排序统计结果。 */
data class StrikeWeightStatsSummary(
    val entryCount: Int,
    val excludedCount: Int,
    val avgScore: Double,
    val avgLoudShare: Double,
    val avgCopperShare: Double,
    val avgCopperTopK: Double,
    val closedCount: Int,
    val bestId: String,
    val worstId: String,
    val topIds: List<String>
)

object StrikeWeightStats {

    /** 汇总主入口：空结果直接给零值统计。 */
    fun summarize(result: StrikeWeightResult): StrikeWeightStatsSummary {
        if (result.entries.isEmpty()) {
            return zero(result.excluded.size)
        }
        val avgScore = average(result.entries.map { it.score })
        val avgLoud = average(result.entries.map { it.loudShare })
        val avgCopper = average(result.entries.map { it.copperShare })
        val avgTopKCopper = average(result.topK.map { it.copperG })
        val closed = result.entries.count { StrikeWeightHost.sharesClosed(it) }
        val best = result.entries.first().itemId
        val worst = result.entries.last().itemId
        return StrikeWeightStatsSummary(
            entryCount = result.entries.size,
            excludedCount = result.excluded.size,
            avgScore = avgScore,
            avgLoudShare = avgLoud,
            avgCopperShare = avgCopper,
            avgCopperTopK = avgTopKCopper,
            closedCount = closed,
            bestId = best,
            worstId = worst,
            topIds = result.topK.map { it.itemId }
        )
    }

    /** TopK 重合度：两方案上榜标识的交集条数；空榜交空榜记 0。 */
    fun overlap(first: StrikeWeightResult, second: StrikeWeightResult): Int {
        val a = first.topK.map { it.itemId }.toSet()
        val b = second.topK.map { it.itemId }.toSet()
        return a.intersect(b).size
    }

    /**
     * 耗铜对照：省铜方案 TopK 耗铜合计 − 均衡方案 TopK 耗铜合计。
     * 负值表示省铜方案更省料；条目不在原始清单中时按 0 计，避免空指针。
     */
    fun copperDelta(
        balanced: StrikeWeightResult,
        saving: StrikeWeightResult,
        items: List<StrikeWeightItem>
    ): Double {
        val copper = items.associate { it.id to it.copperG }
        val balancedSum = balanced.topK.sumOf { copper[it.itemId] ?: 0.0 }
        val savingSum = saving.topK.sumOf { copper[it.itemId] ?: 0.0 }
        return savingSum - balancedSum
    }

    /** 占比闭合率：两段占比闭合的条目 / 总条目；总条目为 0 时回 0。 */
    fun closedRate(stats: StrikeWeightStatsSummary): Double {
        if (stats.entryCount == 0) {
            return 0.0
        }
        return stats.closedCount.toDouble() / stats.entryCount
    }

    /** 排序单调性自检：条目得分应按名次非递增；供回归核对排序未被打乱。 */
    fun isMonotonic(result: StrikeWeightResult): Boolean {
        for (i in 1 until result.entries.size) {
            if (result.entries[i].score > result.entries[i - 1].score + 1e-12) {
                return false
            }
        }
        return true
    }

    /** TopK 耗铜合计（克）：供采购按上榜用料上限备料；空榜回 0。 */
    fun topKCopperTotal(result: StrikeWeightResult): Double {
        return result.topK.sumOf { it.copperG }
    }

    /** 名次得分跨度：榜首得分 − 榜尾得分；跨度越小说明候选铺首水平越接近。 */
    fun scoreSpread(result: StrikeWeightResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        return result.entries.first().score - result.entries.last().score
    }

    /** 空结果零值统计。 */
    private fun zero(excluded: Int): StrikeWeightStatsSummary {
        return StrikeWeightStatsSummary(
            entryCount = 0,
            excludedCount = excluded,
            avgScore = 0.0,
            avgLoudShare = 0.0,
            avgCopperShare = 0.0,
            avgCopperTopK = 0.0,
            closedCount = 0,
            bestId = "",
            worstId = "",
            topIds = emptyList()
        )
    }

    /** 列表均值：空列表回 0，禁止除零。 */
    private fun average(values: List<Double>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (v in values) {
            sum += v
        }
        return sum / values.size
    }
}
