package io.legado.app.core.host.shelfoven

/**
 * 书架烘托统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = nowMs 早于 atMs / Failed 挡回；
 * 空跳数 = 未进入时收到 Tick；钳制数 = 书数越界被钳回；落定数 = 满 600ms 计 settled；
 * 成功数 = 被接受并改了状态的事件。
 */
data class ShelfovenStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val noopCount: Int = 0,
    val clampedCount: Int = 0,
    val settledCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "noopCount" to noopCount,
        "clampedCount" to clampedCount,
        "settledCount" to settledCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfovenStats = ShelfovenStats()
    }
}
