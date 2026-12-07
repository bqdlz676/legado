package io.legado.app.core.host.inlayblank

/**
 * 空态核查统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - eventTotal = Host 收到的每一次核查；
 * - readyCount = 三项齐备且胶量充足的批次；
 * - degradedCount = 胶量偏少的批次；
 * - emptyCount = 命中任一空态的批次；
 * - failedCount = 宽/封厚/胶量非法的批次；
 * - widthZeroCount / coverIllegalCount / glueZeroCount = 三种空态各自命中次数。
 */
data class InlayblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val widthZeroCount: Int = 0,
    val coverIllegalCount: Int = 0,
    val glueZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "widthZeroCount" to widthZeroCount,
        "coverIllegalCount" to coverIllegalCount,
        "glueZeroCount" to glueZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InlayblankStats = InlayblankStats()
    }
}
