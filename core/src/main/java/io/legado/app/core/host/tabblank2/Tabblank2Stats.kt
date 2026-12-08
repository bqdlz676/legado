package io.legado.app.core.host.tabblank2

/**
 * 导航空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 齐备且落点正常次数；
 * missingCount = 缺 Tab 次数；noneCount = 无 Tab 次数；degradedCount = 首启未落书架次数；
 * rejectedCount = Failed 态下被挡回的事件数；invalidCount = 入参越界次数。
 */
data class Tabblank2Stats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val missingCount: Int = 0,
    val noneCount: Int = 0,
    val degradedCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "missingCount" to missingCount,
        "noneCount" to noneCount,
        "degradedCount" to degradedCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Tabblank2Stats = Tabblank2Stats()
    }
}
