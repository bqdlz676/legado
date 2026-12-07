package io.legado.app.core.host.statusblank

/**
 * 顶栏空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：
 * - eventTotal：Host 收口的每一次请求（含空态与失败）；
 * - readyCount：已登记空态描述次数；degradedCount：未登记类型码兜底次数；
 * - emptyCount：描述符缺失次数；failedCount：损坏类型码失败次数。
 */
data class StatusBlankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StatusBlankStats = StatusBlankStats()
    }
}
