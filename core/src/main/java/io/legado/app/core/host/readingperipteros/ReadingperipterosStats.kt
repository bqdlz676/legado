package io.legado.app.core.host.readingperipteros

/**
 * 周柱廊统计只读快照。
 * 为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；适用条件：后续壳层
 * 接线观测打点只消费 [snapshot]，不参与 Ready / Degraded 判定。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 钳制数 = 柱数 / 廊宽越界被钳回；穿风数 = 廊宽 > 2400mm 判定穿风的成功事件；
 * 幂等数 = 连续相同 (柱数, 廊宽) 未改状态；成功数 = 被接受并改了状态的事件。
 */
data class ReadingperipterosStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val draughtyCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "draughtyCount" to draughtyCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingperipterosStats = ReadingperipterosStats()
    }
}
