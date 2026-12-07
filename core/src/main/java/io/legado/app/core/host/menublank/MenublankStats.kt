package io.legado.app.core.host.menublank

/**
 * 菜单空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 空态下被拒的复位；
 * invalidCount = 数值非法被记一次；clampedCount 本包语义下恒为 0，保留字段位对齐契约；
 * cycleCount 本包语义下恒为 0；degradedCount = 本轮评估被降级的事件次数。
 */
data class MenublankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val cycleCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "cycleCount" to cycleCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MenublankStats = MenublankStats()
    }
}
