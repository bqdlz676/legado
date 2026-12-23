package io.legado.app.core.host.inkmargin

/**
 * 墨边统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = Failed 下被挡回的动作；
 * 钳制数 = base 越界钳到 [8,48] 或 top/bottom 越界钳到 [0,96]；
 * 切换数 = 批注态发生 toggled；幂等数 = 重复相同 base 未下发新状态；
 * 成功数 = 被接受并改了状态的事件。本包无丢弃 / 去重支路，对应字段不设。
 */
data class InkMarginStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val toggledCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "toggledCount" to toggledCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkMarginStats = InkMarginStats()
    }
}
