package io.legado.app.core.host.shelfnebris

/**
 * 鹿皮统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = Failed 下被挡回的动作；
 * 钳制数 = 厚度或鞣制轮次越界被钳回；硬化数 = 鞣制轮次 < 2 判硬化；
 * 幂等数 = 重复下发同一厚度 + 同一轮次；成功数 = 被接受并改了状态的事件。
 */
data class ShelfnebrisStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val hardenedCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "hardenedCount" to hardenedCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfnebrisStats = ShelfnebrisStats()
    }
}
