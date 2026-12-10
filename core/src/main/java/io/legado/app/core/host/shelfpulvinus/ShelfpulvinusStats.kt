package io.legado.app.core.host.shelfpulvinus

/**
 * 垫石统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未设垫高 / Failed 下被挡回的动作；
 * 钳制数 = 垫高或承压面越界被钳回；压裂数 = 承压面低于 60 判压裂（收口承压面事件，垫高事件只回读标记不重复累计）；
 * 幂等数 = 同垫高同承压面未改状态；成功数 = 被接受并改了状态的事件。
 */
data class ShelfpulvinusStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val crackedCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "crackedCount" to crackedCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfpulvinusStats = ShelfpulvinusStats()
    }
}
