package io.legado.app.core.host.flapwing

/**
 * 勒口排字统计只读快照（为什么这样做：累计计数与容量判定分离，Host 迁移不读统计；
 * 适用条件：壳层接线观测打点只消费 snapshot，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回；
 * 溢出数 = 书名超出容字上限需缩字；空态数 = 勒口宽为 0；幂等数 = 同参数未改状态；
 * 成功数 = 被接受并改了状态；失败数 = 非法输入进 Failed。
 */
data class FlapwingStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val overflowCount: Int = 0,
    val emptyCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
    val failedCount: Int = 0,
    val lastSeenMs: Long = 0L,
) {

    /** 只读计数快照：键名稳定，供后续接线观测打点；时间戳单列不混入整数计数表。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "overflowCount" to overflowCount,
        "emptyCount" to emptyCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FlapwingStats = FlapwingStats()
    }
}
