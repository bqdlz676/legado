package io.legado.app.core.host.pageruler

/** 行标尺统计只读快照（累计计数，不参与状态判定）。 */
data class RulerStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val degradedCount: Int = 0,
    val clampedCount: Int = 0,
    val linesMeasured: Int = 0,
    val leftoverPxTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "degradedCount" to degradedCount,
        "clampedCount" to clampedCount,
        "linesMeasured" to linesMeasured,
        "leftoverPxTotal" to leftoverPxTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RulerStats = RulerStats()
    }
}
