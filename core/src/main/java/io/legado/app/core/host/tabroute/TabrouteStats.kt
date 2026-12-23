package io.legado.app.core.host.tabroute

/**
 * 路由切换统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；sameCount = 同 Tab 重复点击次数；
 * crossCount = 跨 Tab 切换次数；degradedCount = 跨 Tab 后栈深偏高次数；
 * rejectedCount = Failed 态下被挡回的事件数；invalidCount = 入参越界次数。
 */
data class TabrouteStats(
    val eventTotal: Int = 0,
    val sameCount: Int = 0,
    val crossCount: Int = 0,
    val degradedCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "sameCount" to sameCount,
        "crossCount" to crossCount,
        "degradedCount" to degradedCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TabrouteStats = TabrouteStats()
    }
}
