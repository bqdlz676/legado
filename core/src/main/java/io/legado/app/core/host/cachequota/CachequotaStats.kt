package io.legado.app.core.host.cachequota

/** 配额切分统计只读快照（累计计数，不参与状态判定）。 */
data class QuotaStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val allocatedCount: Int = 0,
    val leftoverUnits: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "allocatedCount" to allocatedCount,
        "leftoverUnits" to leftoverUnits,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: QuotaStats = QuotaStats()
    }
}
