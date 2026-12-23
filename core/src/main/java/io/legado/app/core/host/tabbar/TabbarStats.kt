package io.legado.app.core.host.tabbar

/**
 * 底栏几何统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 几何可布次数；
 * rejectedCount = Failed 态下被挡回的事件数；invalidCount = 入参越界次数。
 */
data class TabbarStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TabbarStats = TabbarStats()
    }
}
