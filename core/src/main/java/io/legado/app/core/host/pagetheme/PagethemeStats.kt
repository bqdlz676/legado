package io.legado.app.core.host.pagetheme

/** 主题切换统计只读快照（累计计数，不参与状态判定）。 */
data class ThemeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val switchedCount: Int = 0,
    val clampedCount: Int = 0,
    val degradedCount: Int = 0,
    val transitionSnap: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "switchedCount" to switchedCount,
        "clampedCount" to clampedCount,
        "degradedCount" to degradedCount,
        "transitionSnap" to transitionSnap,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ThemeStats = ThemeStats()
    }
}
