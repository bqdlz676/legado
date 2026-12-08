package io.legado.app.core.host.ferruleblank

/**
 * 兜底批次汇总：六类案例计数、兜底占比、案例覆盖度、恢复值有效性与平均恢复杖长。
 * 空批次返回全零确定对象；计数按固定案例顺序对齐，便于注记表逐列核对。
 */
object FerruleBlankStats {

    /** 案例台账顺序：与 Model 中 CASE_* 码一一对应，新增案例只在此处追加。 */
    val CASE_ORDER: List<String> = listOf(
        FerruleBlankCodes.CASE_EMPTY,
        FerruleBlankCodes.CASE_ZERO_DIAMETER,
        FerruleBlankCodes.CASE_NEGATIVE_LENGTH,
        FerruleBlankCodes.CASE_ALL_NAN,
        FerruleBlankCodes.CASE_EXTREME_LARGE,
        FerruleBlankCodes.CASE_EXTREME_SMALL,
        FerruleBlankCodes.CASE_OK
    )

    /** 汇总结果：caseCounts 下标与 CASE_ORDER 对齐；invalidRecoveryCount 为越界恢复值条数；
     *  avgRecoveredLengthM 为通过有效性校验条目的平均恢复杖长。 */
    data class FerruleBlankStatsReport(
        val total: Int,
        val fallbackCount: Int,
        val caseCounts: List<Int>,
        val coveredCases: Int,
        val allRecoveredValid: Boolean,
        val invalidRecoveryCount: Int,
        val avgRecoveredLengthM: Double,
        val avgCompleteness: Double,
        val fallbackRate: Double
    )

    /**
     * 批次汇总：一趟遍历同时累计案例计数、兜底数、完整度与有效恢复值；
     * 空批次各比率与均值回零，不做除零；案例顺序与 [CASE_ORDER] 对齐便于逐列核对。
     */
    fun summarize(results: List<FerruleBlankResult>): FerruleBlankStatsReport {
        val counts = MutableList(CASE_ORDER.size) { 0 }
        var fallbackCount = 0
        var invalid = 0
        var validLengthSum = 0.0
        var validCount = 0
        var completenessSum = 0.0
        for (r in results) {
            val idx = CASE_ORDER.indexOf(r.caseCode)
            if (idx >= 0) counts[idx] += 1
            if (r.fallback) fallbackCount += 1
            completenessSum += r.completeness
            if (FerruleBlankHost.isRecoveredValid(r)) {
                validLengthSum += r.recoveredLengthM
                validCount += 1
            } else {
                invalid += 1
            }
        }
        val covered = counts.count { it > 0 }
        val avgLength = if (validCount == 0) 0.0 else validLengthSum / validCount
        val avgCompleteness = if (results.isEmpty()) 0.0 else completenessSum / results.size
        val fallbackRate = if (results.isEmpty()) 0.0 else fallbackCount.toDouble() / results.size
        return FerruleBlankStatsReport(
            total = results.size,
            fallbackCount = fallbackCount,
            caseCounts = counts.toList(),
            coveredCases = covered,
            allRecoveredValid = invalid == 0,
            invalidRecoveryCount = invalid,
            avgRecoveredLengthM = avgLength,
            avgCompleteness = avgCompleteness,
            fallbackRate = fallbackRate
        )
    }
}
