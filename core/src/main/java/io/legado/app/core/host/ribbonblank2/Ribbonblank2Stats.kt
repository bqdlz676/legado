package io.legado.app.core.host.ribbonblank2

/**
 * 丝带空态统计只读快照（为什么这样做：累计计数与空态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；评估数 = 被接受的评估；拒数 = Failed 下被挡回的动作；
 * 非法数 = 触发回落分支的评估；幂等数 = 归一后结果完全相同未改状态；
 * 成功数 = 被接受并改了状态的事件；最近时间戳 = 最后一次注入的 nowMs，未评估时为 0。
 */
data class Ribbonblank2Stats(
    val eventTotal: Int = 0,
    val assessedCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
    val lastStamp: Long = 0L,
) {

    /** 只读快照：键名稳定，计数与时间戳一并对外，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "eventTotal" to eventTotal.toLong(),
        "assessedCount" to assessedCount.toLong(),
        "rejectedCount" to rejectedCount.toLong(),
        "invalidCount" to invalidCount.toLong(),
        "idempotentCount" to idempotentCount.toLong(),
        "successCount" to successCount.toLong(),
        "lastStamp" to lastStamp,
    )

    companion object {
        /** 空统计：全零，时间戳为 0，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Ribbonblank2Stats = Ribbonblank2Stats()
    }
}
