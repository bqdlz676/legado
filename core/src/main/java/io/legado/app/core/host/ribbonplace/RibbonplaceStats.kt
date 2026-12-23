package io.legado.app.core.host.ribbonplace

/**
 * 拖放落点统计只读快照（为什么这样做：累计计数与吸附判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；落下数 = 被接受的拖拽落点；拒数 = Failed / Empty 下被挡回的动作；
 * 钳制数 = 拖拽点越界被钳回；非法数 = 锚点超出页范围被过滤；
 * 幂等数 = 归一后落点完全相同未改状态；成功数 = 被接受并改了状态的事件；
 * 最近时间戳 = 最后一次注入的 nowMs，未有落点时为 0。
 */
data class RibbonplaceStats(
    val eventTotal: Int = 0,
    val droppedCount: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val invalidCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
    val lastStamp: Long = 0L,
) {

    /** 只读快照：键名稳定，计数与时间戳一并对外，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "eventTotal" to eventTotal.toLong(),
        "droppedCount" to droppedCount.toLong(),
        "rejectedCount" to rejectedCount.toLong(),
        "clampedCount" to clampedCount.toLong(),
        "invalidCount" to invalidCount.toLong(),
        "idempotentCount" to idempotentCount.toLong(),
        "successCount" to successCount.toLong(),
        "lastStamp" to lastStamp,
    )

    companion object {
        /** 空统计：全零，时间戳为 0，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RibbonplaceStats = RibbonplaceStats()
    }
}
