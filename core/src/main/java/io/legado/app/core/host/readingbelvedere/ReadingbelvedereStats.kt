package io.legado.app.core.host.readingbelvedere

/**
 * 阅读望楼统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 未设楼高 / Failed 下被挡回的动作；
 * 钳制数 = 楼高或窗比越界被钳回；眩晕数 = 由不眩晕进入眩晕的边沿次数（延续眩晕的后续事件不重复累计）；
 * 幂等数 = 连续同高同窗未改状态；成功数 = 被接受并改了状态的事件。
 */
data class ReadingbelvedereStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val dizzyCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "dizzyCount" to dizzyCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingbelvedereStats = ReadingbelvedereStats()
    }
}
