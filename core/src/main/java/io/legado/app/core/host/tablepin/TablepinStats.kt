package io.legado.app.core.host.tablepin

/** 表头吸附统计只读快照（累计计数，不参与判定）。 */
data class TablepinStats(
    val eventTotal: Int = 0,
    val pinnedCount: Int = 0,
    val slippedCount: Int = 0,
    val clampedCount: Int = 0,
    val rejectedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "pinnedCount" to pinnedCount,
        "slippedCount" to slippedCount,
        "clampedCount" to clampedCount,
        "rejectedCount" to rejectedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TablepinStats = TablepinStats()
    }
}
