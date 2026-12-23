package io.legado.app.core.host.syncconflict

/** 冲突判定统计只读快照（累计计数，不参与状态判定）。 */
data class ConflictStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val conflictCount: Int = 0,
    val localWon: Int = 0,
    val remoteWon: Int = 0,
    val cleanCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "conflictCount" to conflictCount,
        "localWon" to localWon,
        "remoteWon" to remoteWon,
        "cleanCount" to cleanCount,
    )

    companion object {
        val Empty: ConflictStats = ConflictStats()
    }
}
