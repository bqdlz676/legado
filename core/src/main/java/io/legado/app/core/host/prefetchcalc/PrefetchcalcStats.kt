package io.legado.app.core.host.prefetchcalc

/**
 * 预取收益估算统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 估算批次 = 被接受并产出结论的 Estimate 事件；
 * - 缓存章数 = 结论中已缓存章的累计条数；
 * - 累计节省毫秒 = 最近一批各章节省毫秒之和；
 * - 拒数 = 速度非法或字数为负被挡回的次数。
 */
data class PrefetchcalcStats(
    val eventTotal: Int = 0,
    val estimatedCount: Int = 0,
    val cachedCount: Int = 0,
    val totalSavedMs: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "estimatedCount" to estimatedCount,
        "cachedCount" to cachedCount,
        "totalSavedMs" to totalSavedMs,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PrefetchcalcStats = PrefetchcalcStats()
    }
}
