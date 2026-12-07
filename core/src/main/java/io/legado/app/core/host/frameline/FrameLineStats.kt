package io.legado.app.core.host.frameline

/**
 * 线位统计只读快照（为什么这样做：累计计数与线位判定分离，Host 迁移不读统计；
 * 适用条件：壳层接线观测打点只消费 snapshot，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回；
 * 缩版心数 = 内距低于阈值；空态数 = 尚无版心信息；幂等数 = 同尺寸未改状态；
 * 成功数 = 被接受并改了状态；失败数 = 非法输入进 Failed。
 */
data class FrameLineStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val shrinkCount: Int = 0,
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
        "shrinkCount" to shrinkCount,
        "emptyCount" to emptyCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FrameLineStats = FrameLineStats()
    }
}
