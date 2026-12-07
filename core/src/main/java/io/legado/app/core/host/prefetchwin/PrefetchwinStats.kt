package io.legado.app.core.host.prefetchwin

/**
 * 预取窗口统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 解析数 = 被接受并改了状态的 Resolve 事件；
 * - 钳位数 = 中心章原始值越界被钳位的次数；
 * - 空窗口数 = 解析后无任何候选章的次数（如单章书）；
 * - 拒数 = 章节总数非法被挡回的次数。
 */
data class PrefetchwinStats(
    val eventTotal: Int = 0,
    val resolvedCount: Int = 0,
    val clampedCount: Int = 0,
    val emptyCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "resolvedCount" to resolvedCount,
        "clampedCount" to clampedCount,
        "emptyCount" to emptyCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PrefetchwinStats = PrefetchwinStats()
    }
}
