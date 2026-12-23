package io.legado.app.core.host.i18nplurals

/** 复数判定统计只读快照（累计计数，不参与判定）。 */
data class PluralStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val fallbackCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "fallbackCount" to fallbackCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PluralStats = PluralStats()
    }
}
