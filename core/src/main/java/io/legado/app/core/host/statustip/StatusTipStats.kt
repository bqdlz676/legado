package io.legado.app.core.host.statustip

/**
 * 阅读提示统计快照（只读累计，不参与状态判定）。
 *
 * 口径：
 * - eventTotal：Host 收口的每一次请求（含空态与失败）；
 * - readyCount：常规提示次数；degradedCount：时长越界钳制次数；
 * - emptyCount：章节无正文次数；failedCount：非法入参失败次数；
 * - clampedCount：时长被钳制的次数，与 degradedCount 对齐累计；
 * - restCount：休息提示命中次数。
 */
data class StatusTipStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val clampedCount: Int = 0,
    val restCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "clampedCount" to clampedCount,
        "restCount" to restCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StatusTipStats = StatusTipStats()
    }
}
