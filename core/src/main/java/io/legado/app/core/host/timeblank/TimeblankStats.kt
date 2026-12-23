package io.legado.app.core.host.timeblank

/**
 * 阅读时长空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 展示批次 = 被接受并产出结论的 Render 事件；
 * - 兜底批次 = 附临时兜底提示、落 Degraded 的 Render 事件次数；
 * - 拒数 = 附注超长被挡回的次数。
 */
data class TimeblankStats(
    val eventTotal: Int = 0,
    val shownCount: Int = 0,
    val fallbackCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "shownCount" to shownCount,
        "fallbackCount" to fallbackCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TimeblankStats = TimeblankStats()
    }
}
