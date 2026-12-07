package io.legado.app.core.host.statusclock

/**
 * 顶栏时钟统计快照（只读累计，不参与状态判定）。
 *
 * 口径：
 * - eventTotal：Host 收口的每一次请求（含空态与失败）；
 * - readyCount：常规可渲染次数；degradedCount：越界钳制后渲染次数；
 * - emptyCount：读数缺失次数；failedCount：不可修复失败次数；
 * - clampedCount：分钟被钳制的次数，与 degradedCount 对齐累计。
 */
data class StatusClockStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val clampedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "clampedCount" to clampedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StatusClockStats = StatusClockStats()
    }
}
