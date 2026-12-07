package io.legado.app.core.host.readingvestiarium

/**
 * 藏书前室统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未设挂架 / Failed 下被挡回的动作；
 * 钳制数 = 挂架或周转越界被钳回；积压数 = 周转高于 30 判积压的成功事件；
 * 幂等数 = 同挂架同周转未改状态；成功数 = 被接受并改了状态的事件。
 */
data class ReadingvestiariumStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val backloggedCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "backloggedCount" to backloggedCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingvestiariumStats = ReadingvestiariumStats()
    }
}
