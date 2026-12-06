package io.legado.app.core.host.inkbrocade

/**
 * 墨锦统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 书名长度 ≤0；非法数 = 锦种不在白名单；
 * 钳制数 = 单元数越界被钳回；保留数 = 换锦种时保留既有单元数；
 * 成功数 = 被接受并改了状态的事件。
 */
data class InkbrocadeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val keptCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "keptCount" to keptCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkbrocadeStats = InkbrocadeStats()
    }
}
