package io.legado.app.core.host.cacheledger

/** 缓存账统计只读快照（累计计数，不参与状态判定）。 */
data class LedgerStats(
    val eventTotal: Int = 0,
    val hitCount: Int = 0,
    val evictCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val hitRate: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "hitCount" to hitCount,
        "evictCount" to evictCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "hitRate" to hitRate,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LedgerStats = LedgerStats()
    }
}
