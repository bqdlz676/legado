package io.legado.app.core.host.mandashblank

/**
 * 空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；blankCount = 命中空态的批次；
 * zeroLengthCount = 线长为零的批次；penInvalidCount = 笔宽非法的批次；
 * gapZeroCount = 间隙为零的批次；rejectedCount = 非法参数或 Failed 状态下拒收的批次。
 * 空序列记 Empty，不除零。
 */
data class DashblankStats(
    val eventTotal: Int = 0,
    val blankCount: Int = 0,
    val zeroLengthCount: Int = 0,
    val penInvalidCount: Int = 0,
    val gapZeroCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "blankCount" to blankCount,
        "zeroLengthCount" to zeroLengthCount,
        "penInvalidCount" to penInvalidCount,
        "gapZeroCount" to gapZeroCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DashblankStats = DashblankStats()
    }
}
