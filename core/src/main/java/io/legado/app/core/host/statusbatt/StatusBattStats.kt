package io.legado.app.core.host.statusbatt

/**
 * 顶栏电量统计快照（只读累计，不参与状态判定）。
 *
 * 口径：
 * - eventTotal：Host 收口的每一次请求（含空态与失败）；
 * - readyCount：常规档位次数；degradedCount：上沿越界钳制次数；
 * - emptyCount：读数未知次数；failedCount：不可修复失败次数；
 * - clampedCount：电量被钳制的次数，与 degradedCount 对齐累计；
 * - warnCount：低电提醒命中次数（含充电前的低电判定）。
 */
data class StatusBattStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val clampedCount: Int = 0,
    val warnCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "clampedCount" to clampedCount,
        "warnCount" to warnCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StatusBattStats = StatusBattStats()
    }
}
