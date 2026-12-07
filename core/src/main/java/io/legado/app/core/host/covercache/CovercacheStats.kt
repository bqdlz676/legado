package io.legado.app.core.host.covercache

/**
 * 封面缓存统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - hitCount = 命中缓存键的查询次数；
 * - missCount = 未命中缓存键的查询次数；
 * - evictedCount = 超容量或缩容逐出的条目次数；
 * - overwriteCount = 同键重复写入覆盖标签的次数；
 * - invalidCount = 书 id / 尺寸非法或容量低于下限的次数；
 * - rejectedCount = 空缓存下手动逐出被拒收的次数（预留观测位）。
 */
data class CovercacheStats(
    val eventTotal: Int = 0,
    val hitCount: Int = 0,
    val missCount: Int = 0,
    val evictedCount: Int = 0,
    val overwriteCount: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "hitCount" to hitCount,
        "missCount" to missCount,
        "evictedCount" to evictedCount,
        "overwriteCount" to overwriteCount,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CovercacheStats = CovercacheStats()
    }
}
