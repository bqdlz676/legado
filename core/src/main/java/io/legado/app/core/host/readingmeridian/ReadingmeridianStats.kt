package io.legado.app.core.host.readingmeridian

/**
 * 阅读子午统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = Failed 下被挡回的动作；
 * 回绕数 = 小时越界按 24 小时制取模；回落数 = 未命中四段档位回落 "夜"；
 * 幂等数 = 同一小时重复下发未改状态；成功数 = 被接受并改了状态的事件。
 */
data class ReadingmeridianStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val wrappedCount: Int = 0,
    val invalidCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "wrappedCount" to wrappedCount,
        "invalidCount" to invalidCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingmeridianStats = ReadingmeridianStats()
    }
}
