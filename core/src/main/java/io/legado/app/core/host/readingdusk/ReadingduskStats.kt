package io.legado.app.core.host.readingdusk

/**
 * 黄昏统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = Failed 下被挡回的动作；
 * 钳制数 = 日落时刻越界；回绕数 = 当前分钟越界取模；结束数 = 进入日落后 40 分钟之外；
 * 空闲数 = 早于日落前一小时；幂等数 = 连续相同输入重复事件；成功数 = 被接受并改了状态的事件。
 */
data class ReadingduskStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val wrappedCount: Int = 0,
    val endedCount: Int = 0,
    val idleCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "wrappedCount" to wrappedCount,
        "endedCount" to endedCount,
        "idleCount" to idleCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingduskStats = ReadingduskStats()
    }
}
