package io.legado.app.core.host.tabblank

/**
 * 页签空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；常规数 = 判定为可展示的次数；
 * 无页签 / 页高过小 / 全部隐藏各计一次空态；拒绝数 = 空态 / Failed 下被挡回；非法数 = 入参越界。
 */
data class TabblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val noneCount: Int = 0,
    val tooShortCount: Int = 0,
    val allHiddenCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "noneCount" to noneCount,
        "tooShortCount" to tooShortCount,
        "allHiddenCount" to allHiddenCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TabblankStats = TabblankStats()
    }
}
