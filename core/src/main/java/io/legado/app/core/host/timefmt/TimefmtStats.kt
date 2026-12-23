package io.legado.app.core.host.timefmt

/**
 * 时长文本格式化统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 格式化批次 = 被接受并产出结论的 Format 事件；
 * - 截断批次 = 落 CAPPED 档的 Format 事件次数；
 * - 拒数 = 负秒数被挡回的次数。
 */
data class TimefmtStats(
    val eventTotal: Int = 0,
    val formattedCount: Int = 0,
    val cappedCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "formattedCount" to formattedCount,
        "cappedCount" to cappedCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TimefmtStats = TimefmtStats()
    }
}
