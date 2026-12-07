package io.legado.app.core.host.pageshow

/** 显示总开关统计只读快照（累计计数，不参与状态判定）。 */
data class ShowStats(
    val eventTotal: Int = 0,
    val resolvedCount: Int = 0,
    val toggledCount: Int = 0,
    val overriddenCount: Int = 0,
    val invalidCount: Int = 0,
    val hiddenCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "resolvedCount" to resolvedCount,
        "toggledCount" to toggledCount,
        "overriddenCount" to overriddenCount,
        "invalidCount" to invalidCount,
        "hiddenCount" to hiddenCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShowStats = ShowStats()
    }
}
