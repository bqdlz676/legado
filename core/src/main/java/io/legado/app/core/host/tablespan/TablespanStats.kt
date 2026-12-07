package io.legado.app.core.host.tablespan

/** 合并展开统计只读快照（累计计数，不参与判定）。 */
data class TablespanStats(
    val eventTotal: Int = 0,
    val placedCount: Int = 0,
    val conflictCount: Int = 0,
    val rejectedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "placedCount" to placedCount,
        "conflictCount" to conflictCount,
        "rejectedCount" to rejectedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TablespanStats = TablespanStats()
    }
}
