package io.legado.app.core.host.srcrepair

/** 修补统计只读快照（累计计数，不参与判定）。 */
data class SrcrepairStats(
    val eventTotal: Int = 0,
    val droppedEmpty: Int = 0,
    val addedProtocol: Int = 0,
    val deduped: Int = 0,
    val unfixable: Int = 0,
    val rejectedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "droppedEmpty" to droppedEmpty,
        "addedProtocol" to addedProtocol,
        "deduped" to deduped,
        "unfixable" to unfixable,
        "rejectedCount" to rejectedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SrcrepairStats = SrcrepairStats()
    }
}
