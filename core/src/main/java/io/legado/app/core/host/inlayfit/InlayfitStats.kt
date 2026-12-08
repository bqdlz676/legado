package io.legado.app.core.host.inlayfit

/**
 * 平齐度统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - eventTotal = Host 收到的每一次平齐查询；
 * - readyCount = 平齐（|凸出量| ≤ 1）的批次；
 * - degradedCount = 凸出或下陷超容差的批次；
 * - emptyCount = 嵌片厚为零的批次；
 * - failedCount = 厚度/封厚/深度非法的批次；
 * - flushCount = 平齐批次计数，与 readyCount 同口径；
 * - totalProtrusion = 凸出量累计（带符号），供台账核对。
 */
data class InlayfitStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val flushCount: Int = 0,
    val totalProtrusion: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "flushCount" to flushCount,
        "totalProtrusion" to totalProtrusion,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InlayfitStats = InlayfitStats()
    }
}
