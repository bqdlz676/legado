package io.legado.app.core.host.menupick

/**
 * 菜单取舍统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 在 Failed / 空态下被拒的动作；
 * invalidCount = 非法条件（负选区长度）被记一次；clampedCount = 选区长度被夹回 0 的次数；
 * cycleCount 本包语义下恒为 0，保留字段位对齐统计契约；degradedCount = 本轮输入被降级的事件次数。
 */
data class MenupickStats(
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
        val Empty: MenupickStats = MenupickStats()
    }
}
