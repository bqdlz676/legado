package io.legado.app.core.host.readingcrypta

/**
 * 阅读地窖统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未设拱跨 / Failed 下被挡回的动作；
 * 非法数 = 非有限浮点进入 Failed（本包公开 Int 事件集当前不可达，保留对称位）；
 * 钳制数 = 拱跨或柱距越界被钳回；渗水数 = 柱距 > 5000mm 判了渗水；
 * 幂等数 = 连续同拱跨同柱距未改状态；成功数 = 被接受并改了状态的事件。
 */
data class ReadingcryptaStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val failedCount: Int = 0,
    val clampedCount: Int = 0,
    val seepageCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "failedCount" to failedCount,
        "clampedCount" to clampedCount,
        "seepageCount" to seepageCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingcryptaStats = ReadingcryptaStats()
    }
}
