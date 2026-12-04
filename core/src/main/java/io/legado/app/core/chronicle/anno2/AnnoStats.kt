package io.legado.app.core.chronicle.anno2

/**
 * 纪年批次只读统计快照。
 *
 * @param spanCount 有效区间数（invalid 不计入）
 * @param swappedCount 起止互换区间数
 * @param invalidCount 非法区间数
 * @param avgSpan 平均跨度（有效区间跨度之和 / 有效区间数）；无有效区间为 0，不除零
 */
data class AnnoStats(
    val spanCount: Long,
    val swappedCount: Long,
    val invalidCount: Long,
    val avgSpan: Double,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: AnnoStats = AnnoStats(0, 0, 0, 0.0)
    }
}

/**
 * 纪年区间统计累加器：规整区间就地上报，[snapshot] 冻结一帧只读快照。
 *
 * 为什么均值只按有效区间摊：invalid 区间长度记 0，若计入分母会把合法跨度拉低；
 * 故分母只数 [AnnoSpan.invalid] = false 的区间。
 */
class AnnoStatsRecorder {

    private var spanCount = 0L
    private var swappedCount = 0L
    private var invalidCount = 0L
    private var totalSpan = 0L

    /** 上报一个区间；invalid 单独入账，不计入有效区间与跨度和。 */
    fun record(span: AnnoSpan) {
        if (span.invalid) {
            invalidCount++
            return
        }
        spanCount++
        if (span.swapped) swappedCount++
        totalSpan += span.length
    }

    /** 取当前计数只读快照；无有效区间时均值返 0。 */
    fun snapshot(): AnnoStats {
        val avg = if (spanCount == 0L) 0.0 else totalSpan.toDouble() / spanCount
        return AnnoStats(
            spanCount = spanCount,
            swappedCount = swappedCount,
            invalidCount = invalidCount,
            avgSpan = avg,
        )
    }
}
