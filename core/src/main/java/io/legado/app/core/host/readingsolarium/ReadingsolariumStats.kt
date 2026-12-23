package io.legado.app.core.host.readingsolarium

/**
 * 晒台统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未设晒台宽 / Failed 下被挡回的动作；
 * 钳制数 = 晒台宽或遮篷数越界被钳回；刺眼数 = 光感强度 > 0.8 晒台反光刺眼；
 * 幂等数 = 与当前已存值完全相同、未改状态的重复下发；成功数 = 被接受并改了状态的事件。
 */
data class ReadingsolariumStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val harshCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "harshCount" to harshCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingsolariumStats = ReadingsolariumStats()
    }
}
