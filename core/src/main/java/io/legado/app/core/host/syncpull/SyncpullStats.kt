package io.legado.app.core.host.syncpull

/** 拉后合并统计只读快照（累计计数，不参与状态判定）。 */
data class PullStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val localWon: Int = 0,
    val remoteWon: Int = 0,
    val addedCount: Int = 0,
    val pendingMissingCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "localWon" to localWon,
        "remoteWon" to remoteWon,
        "addedCount" to addedCount,
        "pendingMissingCount" to pendingMissingCount,
    )

    companion object {
        val Empty: PullStats = PullStats()
    }
}
