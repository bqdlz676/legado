package io.legado.app.core.host.tablegloss

/** 表注落位统计只读快照（累计计数，不参与判定）。 */
data class TableglossStats(
    val eventTotal: Int = 0,
    val belowCount: Int = 0,
    val sideCount: Int = 0,
    val rejectedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "belowCount" to belowCount,
        "sideCount" to sideCount,
        "rejectedCount" to rejectedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TableglossStats = TableglossStats()
    }
}
