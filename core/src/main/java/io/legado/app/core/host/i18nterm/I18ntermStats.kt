package io.legado.app.core.host.i18nterm

/** 术语一致性统计只读快照（累计计数，不参与判定）。 */
data class TermStats(
    val eventTotal: Int = 0,
    val checkedCount: Int = 0,
    val conflictGroups: Int = 0,
    val conflictEntries: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "checkedCount" to checkedCount,
        "conflictGroups" to conflictGroups,
        "conflictEntries" to conflictEntries,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TermStats = TermStats()
    }
}
