package io.legado.app.core.host.menugroup

/**
 * 菜单分组统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 目标分组不存在被拒的折叠切换；
 * invalidCount = 空 id 条目被丢弃的次数；clampedCount 本包语义下恒为 0，保留字段位对齐契约；
 * cycleCount 本包语义下恒为 0；degradedCount = 本轮条目被降级的事件次数。
 */
data class MenugroupStats(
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
        val Empty: MenugroupStats = MenugroupStats()
    }
}
