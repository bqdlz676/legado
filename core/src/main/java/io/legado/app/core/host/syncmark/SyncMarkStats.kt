package io.legado.app.core.host.syncmark

/**
 * 标记同步统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 清单中不存在的 id；
 * 非法数、钳制数、逐出数、覆盖数本包恒为 0，保留字段位以对齐三包统计契约；
 * 平局数 = 合并时 createdAtMs 相同、取远端胜出的次数；
 * 跨书键数 = 远端与本地同 id 不同 bookId、另立条目的次数。
 */
data class SyncMarkStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val evictedCount: Int = 0,
    val overwriteCount: Int = 0,
    val tieRemoteCount: Int = 0,
    val keyedByBookCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "evictedCount" to evictedCount,
        "overwriteCount" to overwriteCount,
        "tieRemoteCount" to tieRemoteCount,
        "keyedByBookCount" to keyedByBookCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SyncMarkStats = SyncMarkStats()
    }
}
