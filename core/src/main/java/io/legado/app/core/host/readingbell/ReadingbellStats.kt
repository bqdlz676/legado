package io.legado.app.core.host.readingbell

/**
 * 阅读铃统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 静音 / 未设间隔 / Failed 下被挡回的动作；
 * 钳制数 = 间隔越界；回绕数 = 下一铃时刻跨日；重映射数 = 间隔变化后按比例重算；
 * 幂等数 = 同一时刻重复敲铃；成功数 = 被接受并改了状态的事件。
 */
data class ReadingbellStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val wrappedCount: Int = 0,
    val remappedCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "wrappedCount" to wrappedCount,
        "remappedCount" to remappedCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingbellStats = ReadingbellStats()
    }
}
