package io.legado.app.core.host.dimauto

/**
 * 时段自动定档统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 时刻顺序错 / 非有限亮度等非法输入；钳制数 = 亮度被边界钳回的次数；
 * 连续数 = 相邻两条读数同属夜间分支的次数；成功数 = 被接受并改了状态的事件。
 */
data class DimautoStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val continuityCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "continuityCount" to continuityCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DimautoStats = DimautoStats()
    }
}
