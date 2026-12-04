package io.legado.app.core.campaign.formation2

/**
 * 编排画像只读快照。
 *
 * @param arrangeCount 上报的编排次数
 * @param emptyCount 兵力为 0 的空阵次数
 * @param paddedCount 末行补齐（末行未满编）发生次数
 * @param avgColWidth 平均面宽；无记录时为 0，不除零
 */
data class FormStats(
    val arrangeCount: Long,
    val emptyCount: Long,
    val paddedCount: Long,
    val avgColWidth: Double,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: FormStats = FormStats(0, 0, 0, 0.0)
    }
}

/**
 * 编排计数累加器：逐次编排上报空阵 / 末行补齐 / 面宽，快照冻结一帧。
 *
 * 为什么计数与编排器分件：编排器保持纯函数口径，统计由上层链路按需挂载，
 * 互不引用类型，三包可独立复用。
 */
class FormStatsRecorder {

    private var arrangeCount = 0L
    private var emptyCount = 0L
    private var paddedCount = 0L
    private var colWidthSum = 0L

    /** 上报一次编排结果。 */
    fun record(outcome: FormOutcome) {
        arrangeCount++
        if (outcome.empty) emptyCount++
        if (!outcome.empty && outcome.lastRowCount < outcome.cols) paddedCount++
        colWidthSum += outcome.cols.toLong()
    }

    /** 取只读快照；平均面宽按编排次数摊，零记录返 0。 */
    fun snapshot(): FormStats {
        val avg = if (arrangeCount == 0L) 0.0 else colWidthSum.toDouble() / arrangeCount
        return FormStats(arrangeCount, emptyCount, paddedCount, avg)
    }
}
