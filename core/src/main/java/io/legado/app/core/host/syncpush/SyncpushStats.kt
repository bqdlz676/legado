package io.legado.app.core.host.syncpush

/** 推前打包统计只读快照（累计计数，不参与状态判定）。 */
data class PushStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val newCount: Int = 0,
    val changedCount: Int = 0,
    val alreadySyncedCount: Int = 0,
    val pendingCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "newCount" to newCount,
        "changedCount" to changedCount,
        "alreadySyncedCount" to alreadySyncedCount,
        "pendingCount" to pendingCount,
    )

    companion object {
        val Empty: PushStats = PushStats()
    }
}
