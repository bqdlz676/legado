package io.legado.app.core.host.timelinelegend

/**
 * 时间轴图例统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = Toggle 未知 id；钳制数 = 密度档越界被钳的次数；去重数 = 同 label 被丢弃的带；
 * 缺年份数 = startYear 为 null 的带；成功数 = 被接受并改了状态的事件。
 * 本包无逐出支路，对应字段不设。
 */
data class TimelineLegendStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val dedupedCount: Int = 0,
    val missingYearCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "dedupedCount" to dedupedCount,
        "missingYearCount" to missingYearCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TimelineLegendStats = TimelineLegendStats()
    }
}
