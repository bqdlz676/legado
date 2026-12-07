package io.legado.app.core.host.layoutcache

/**
 * 分页缓存统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；touchCount = 触碰次数；
 * hitCount = 命中次数；missCount = 未命中次数；evictCount = 淘汰条目次数；
 * invalidCount = 参数非法次数。
 */
data class LayoutcacheStats(
    val eventTotal: Int = 0,
    val touchCount: Int = 0,
    val hitCount: Int = 0,
    val missCount: Int = 0,
    val evictCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "touchCount" to touchCount,
        "hitCount" to hitCount,
        "missCount" to missCount,
        "evictCount" to evictCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LayoutcacheStats = LayoutcacheStats()
    }
}
