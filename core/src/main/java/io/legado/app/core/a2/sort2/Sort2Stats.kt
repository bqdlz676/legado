package io.legado.app.core.a2.sort2

/**
 * 排序域只读统计快照。
 *
 * 为什么做成不可变快照：统计件被列表层与埋点层随时读取，字段全只读，避免上层顺手改计数
 * 造成显示值与排序记录脱节；空批归 [EMPTY]，各计数归零、均值为 0。
 *
 * @param sortCount 上报排序次数
 * @param rowCount 累计参与排序的行数
 * @param missingKeyCount 缺失键槽位累计
 * @param invalidCount 非法兜底（invalid）次数
 * @param avgComparisons 每次排序平均比较次数（按排序次数摊，零次为 0）
 */
data class Sort2Stats(
    val sortCount: Int,
    val rowCount: Int,
    val missingKeyCount: Int,
    val invalidCount: Int,
    val avgComparisons: Double,
) {

    companion object {
        /** 空批基线：全部归零，供空态与兜底直接复用。 */
        val EMPTY = Sort2Stats(
            sortCount = 0,
            rowCount = 0,
            missingKeyCount = 0,
            invalidCount = 0,
            avgComparisons = 0.0,
        )
    }

    /** 是否有任何上报排序；空态上层可直接走兜底展示。 */
    val nonEmpty: Boolean
        get() = sortCount > 0

    /** 非法排序占比；零次为 0，不除零。 */
    fun invalidRatio(): Double =
        if (sortCount == 0) 0.0 else invalidCount.toDouble() / sortCount
}

/**
 * 排序统计累加器：逐次上报排序结果，冻结一帧只读快照。
 *
 * 为什么比较次数按排序次数摊：比较次数随键数与行数波动，按行摊会稀释长排序的成本；
 * 这里均值口径与一次排序事件对齐。
 */
class Sort2StatsRecorder {

    private var sortCount = 0
    private var rowCount = 0
    private var missingKeyCount = 0
    private var invalidCount = 0
    private var comparisonSum = 0

    /**
     * 上报一次排序结果：累计行数、缺失槽位、非法计数与比较次数和。
     */
    fun record(outcome: SortOutcome) {
        sortCount++
        rowCount += outcome.rows.size
        missingKeyCount += outcome.missingSlots
        comparisonSum += outcome.comparisons
        if (outcome.verdict == Sort2Verdict.Invalid) {
            invalidCount++
        }
    }

    /** 取当前计数只读快照；平均比较次数按排序次数摊，零次返 0，不除零。 */
    fun snapshot(): Sort2Stats {
        val avg = if (sortCount == 0) 0.0 else comparisonSum.toDouble() / sortCount
        return Sort2Stats(
            sortCount = sortCount,
            rowCount = rowCount,
            missingKeyCount = missingKeyCount,
            invalidCount = invalidCount,
            avgComparisons = avg,
        )
    }
}
