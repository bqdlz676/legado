package io.legado.app.core.host.tabsearch

/**
 * 搜索浮层统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；shelfCount = 书架判定次数；
 * otherTabCount = 他 Tab 不挂入口次数；expandedCount = 书架展开次数；
 * emptyCount = 无视图次数；degradedCount = 框体过高裁剪次数；
 * rejectedCount = Failed 态下被挡回的事件数；invalidCount = 入参越界次数。
 */
data class TabsearchStats(
    val eventTotal: Int = 0,
    val shelfCount: Int = 0,
    val otherTabCount: Int = 0,
    val expandedCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "shelfCount" to shelfCount,
        "otherTabCount" to otherTabCount,
        "expandedCount" to expandedCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TabsearchStats = TabsearchStats()
    }
}
