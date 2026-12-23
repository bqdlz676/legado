package io.legado.app.core.host.exlibblank

/**
 * 空态判定统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 负参数 / Failed 挡回；
 * 空态数 = 命中三类空态之一的批次；齐备数 = 票、签、时间三项均在场的批次。
 */
data class ExlibblankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val blankCount: Int = 0,
    val readyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "blankCount" to blankCount,
        "readyCount" to readyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExlibblankStats = ExlibblankStats()
    }
}
