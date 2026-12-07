package io.legado.app.core.host.i18nwrap

/** 断行统计只读快照（累计计数，不参与判定）。 */
data class WrapStats(
    val eventTotal: Int = 0,
    val wrappedCount: Int = 0,
    val overflowCount: Int = 0,
    val rejectedCount: Int = 0,
    val lineTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "wrappedCount" to wrappedCount,
        "overflowCount" to overflowCount,
        "rejectedCount" to rejectedCount,
        "lineTotal" to lineTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WrapStats = WrapStats()
    }
}
