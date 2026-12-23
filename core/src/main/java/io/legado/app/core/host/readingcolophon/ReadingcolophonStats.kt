package io.legado.app.core.host.readingcolophon

/**
 * 尾记统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 计数为负被丢弃的记录数；
 * entryCount = 最近一趟有效记录数；finishCount = Finish 事件次数；discardedCount
 * 与 invalidCount 同口径（负计数整条丢弃）；chapterCount = 当前记录覆盖的不同章数；
 * rejectedCount 本包无拒收支路，恒 0。
 */
data class ReadingcolophonStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val entryCount: Int = 0,
    val finishCount: Int = 0,
    val discardedCount: Int = 0,
    val chapterCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "entryCount" to entryCount,
        "finishCount" to finishCount,
        "discardedCount" to discardedCount,
        "chapterCount" to chapterCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingcolophonStats = ReadingcolophonStats()
    }
}
