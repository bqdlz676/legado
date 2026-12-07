package io.legado.app.core.host.smokeweight

/**
 * 双权重排序运行统计。
 * 累计调用、参与条目、交付 TopK 条数、被筛除条数与总分汇总，并按两套方案与错误码分别计数。
 */
data class SmokeWeightStats(
    /** 累计排序调用次数。 */
    val rankCalls: Long = 0,
    /** 累计入表条目数（含被筛除的无效条目）。 */
    val totalItems: Long = 0,
    /** 通过合法性筛除、真正参与打分的条目数。 */
    val eligibleItems: Long = 0,
    /** 被筛除的无效条目数。 */
    val droppedItems: Long = 0,
    /** 累计交付的 TopK 条数。 */
    val deliveredTopK: Long = 0,
    /** 成功排序的总分之和，用于求均分。 */
    val compositeSum: Double = 0.0,
    /** 成功排序的总分样本数，与 compositeSum 配套，避免把空表计入均分。 */
    val compositeSamples: Long = 0,
    /** 按方案统计调用次数。 */
    val schemeByCount: Map<WeightScheme, Long> = emptyMap(),
    /** 按错误码统计调用次数。 */
    val errorByCode: Map<SmokeWeightError, Long> = emptyMap()
) {

    /** 由一次结果产出下一份快照；Host 调用后替换自身统计。 */
    fun append(result: SmokeWeightResult, inputCount: Int): SmokeWeightStats {
        val nextCalls = rankCalls + 1
        val nextTotal = totalItems + inputCount
        val nextEligible = eligibleItems + result.eligibleCount
        val nextDropped = droppedItems + result.droppedCount
        val nextDelivered = deliveredTopK + result.ranks.size

        val compositeSumNext = if (result.errorCode == SmokeWeightError.OK) {
            compositeSum + result.ranks.sumOf { it.composite }
        } else {
            compositeSum
        }
        val nextSamples = if (result.errorCode == SmokeWeightError.OK) {
            compositeSamples + result.ranks.size
        } else {
            compositeSamples
        }

        val schemeKey = result.scheme
        val nextScheme = schemeByCount +
                (schemeKey to (schemeByCount[schemeKey] ?: 0L) + 1L)

        val codeKey = result.errorCode
        val nextError = errorByCode +
                (codeKey to (errorByCode[codeKey] ?: 0L) + 1L)

        return copy(
            rankCalls = nextCalls,
            totalItems = nextTotal,
            eligibleItems = nextEligible,
            droppedItems = nextDropped,
            deliveredTopK = nextDelivered,
            compositeSum = compositeSumNext,
            compositeSamples = nextSamples,
            schemeByCount = nextScheme,
            errorByCode = nextError
        )
    }

    /** 指定方案的调用次数；未出现过返回 0。 */
    fun countOf(scheme: WeightScheme): Long = schemeByCount[scheme] ?: 0L

    /** 指定错误码的次数；未出现过返回 0。 */
    fun countOf(code: SmokeWeightError): Long = errorByCode[code] ?: 0L

    /** 平均每次入表条目数；无调用取 0，避免除零。 */
    fun averageItemsPerCall(): Double {
        if (rankCalls == 0L) return 0.0
        return totalItems.toDouble() / rankCalls
    }

    /** 条目有效率：筛除后占入表的比例；无调用取 0。 */
    fun eligibilityRate(): Double {
        if (totalItems == 0L) return 0.0
        return eligibleItems.toDouble() / totalItems
    }

    /** 被筛除率：脏条目占入表的比例；无调用取 0。 */
    fun dropRate(): Double {
        if (totalItems == 0L) return 0.0
        return droppedItems.toDouble() / totalItems
    }

    /** 交付条目的平均总分；无样本返回 0。 */
    fun averageComposite(): Double {
        if (compositeSamples == 0L) return 0.0
        return compositeSum / compositeSamples
    }

    /** 指定方案占成功调用的比例；无调用返回 0。 */
    fun schemeShare(scheme: WeightScheme): Double {
        if (rankCalls == 0L) return 0.0
        return countOf(scheme).toDouble() / rankCalls
    }
}
