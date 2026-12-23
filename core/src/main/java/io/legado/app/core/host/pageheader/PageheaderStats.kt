package io.legado.app.core.host.pageheader

/** 页眉装配统计只读快照（累计计数，不参与状态判定）。 */
data class HeaderStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val droppedCount: Int = 0,
    val truncatedCount: Int = 0,
    val retainedCount: Int = 0,
    val segmentCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "droppedCount" to droppedCount,
        "truncatedCount" to truncatedCount,
        "retainedCount" to retainedCount,
        "segmentCount" to segmentCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HeaderStats = HeaderStats()
    }
}
