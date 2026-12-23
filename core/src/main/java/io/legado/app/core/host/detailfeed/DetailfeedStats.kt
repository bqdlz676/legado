package io.legado.app.core.host.detailfeed

/**
 * 条目流装配统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒入数 = 标识 / 标题空白；
 * 非法数 = 不变量失守；成功数 = 被接受并改了状态的事件；钳制数 = 权重越界被钳回；
 * 丢弃数 = 被拒入的条目；装配数 = 最终进入有序流的条目。
 */
data class DetailfeedStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
    val clampedCount: Int = 0,
    val droppedCount: Int = 0,
    val assembledCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
        "clampedCount" to clampedCount,
        "droppedCount" to droppedCount,
        "assembledCount" to assembledCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DetailfeedStats = DetailfeedStats()
    }
}
