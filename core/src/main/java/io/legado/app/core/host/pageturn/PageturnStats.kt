package io.legado.app.core.host.pageturn

/** 翻页进度统计只读快照（累计计数，不参与状态判定）。 */
data class TurnStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val degradedCount: Int = 0,
    val progressSnap: Int = 0,
    val remainingSnap: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "degradedCount" to degradedCount,
        "progressSnap" to progressSnap,
        "remainingSnap" to remainingSnap,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TurnStats = TurnStats()
    }
}
