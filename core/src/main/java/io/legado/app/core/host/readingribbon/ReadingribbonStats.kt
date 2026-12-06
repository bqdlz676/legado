package io.legado.app.core.host.readingribbon

/**
 * 丝带书签统计只读快照（累计计数，不参与状态判定）；data class 由编译器生成
 * copy/equals/hashCode/toString，本件不手写任何等价关系方法。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 进度回退被挡回；非法数 = 配色回落兜底；
 * 钳制数 = 进度 / 带长 / 打结位置被钳在合法边界内的次数；成功数 = 被接受并改了快照的事件。
 * 本包无丢弃 / 吸附支路，对应字段不设。
 */
data class ReadingribbonStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingribbonStats = ReadingribbonStats()
    }
}
