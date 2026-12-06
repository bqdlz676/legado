package io.legado.app.core.host.readingimpluvium

/**
 * 阅读天井蓄水池统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未设池面积 / Failed 下被挡回的动作；
 * 钳制数 = 面积或挑出越界被钳回；溢水数 = 挑出 < 500mm 判溢水的成功事件；
 * 幂等数 = 连续同面积同挑出未改状态；成功数 = 被接受并改了状态的事件。
 */
data class ReadingimpluviumStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val overflowingCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "overflowingCount" to overflowingCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingimpluviumStats = ReadingimpluviumStats()
    }
}
