package io.legado.app.core.host.srcdigest

/** 摘要统计只读快照（累计计数，不参与判定）。 */
data class SrcdigestStats(
    val eventTotal: Int = 0,
    val missingFieldCount: Int = 0,
    val degradedRuleCount: Int = 0,
    val rejectedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "missingFieldCount" to missingFieldCount,
        "degradedRuleCount" to degradedRuleCount,
        "rejectedCount" to rejectedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SrcdigestStats = SrcdigestStats()
    }
}
