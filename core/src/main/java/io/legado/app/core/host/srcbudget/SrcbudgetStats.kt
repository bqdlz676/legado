package io.legado.app.core.host.srcbudget

/** 预算统计只读快照（累计计数，不参与判定）。 */
data class SrcbudgetStats(
    val eventTotal: Int = 0,
    val overCount: Int = 0,
    val rejectedCount: Int = 0,
    val successCount: Int = 0,
    val totalScore: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "overCount" to overCount,
        "rejectedCount" to rejectedCount,
        "successCount" to successCount,
        "totalScore" to totalScore,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SrcbudgetStats = SrcbudgetStats()
    }
}
