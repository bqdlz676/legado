package io.legado.app.core.host.cachewarm

/** 预取窗口统计只读快照（累计计数，不参与状态判定）。 */
data class WarmStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val plannedCount: Int = 0,
    val emptyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "plannedCount" to plannedCount,
        "emptyCount" to emptyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WarmStats = WarmStats()
    }
}
