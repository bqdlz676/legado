package io.legado.app.core.host.pageblankx

/** 空态探测统计只读快照（累计计数，不参与状态判定）。 */
data class BlankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val blankSingleCount: Int = 0,
    val blankMultiCount: Int = 0,
    val resolvedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "blankSingleCount" to blankSingleCount,
        "blankMultiCount" to blankMultiCount,
        "resolvedCount" to resolvedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BlankStats = BlankStats()
    }
}
