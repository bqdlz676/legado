package io.legado.app.core.host.bleedstop

/**
 * 定型统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐各包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未开始 / Failed 下被挡回的动作；
 * 定型数 = 观测达到定型条件的成功事件；幂等数 = 连续同一毫秒戳未改状态；
 * 倒退数 = 观测戳早于起始戳的事件；成功数 = 被接受并改了状态的事件。
 */
data class StopStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val settledCount: Int = 0,
    val idempotentCount: Int = 0,
    val backwardCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "settledCount" to settledCount,
        "idempotentCount" to idempotentCount,
        "backwardCount" to backwardCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StopStats = StopStats()
    }
}
