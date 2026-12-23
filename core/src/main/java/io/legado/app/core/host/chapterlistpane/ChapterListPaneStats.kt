package io.legado.app.core.host.chapterlistpane

/**
 * 章节列表面板统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的全部事件；拒数 = Jump / MarkRead 索引越界被驳回；
 * 优先数 = 当前行 READ 让位于 CURRENT；重复数 = 同索引重复 MarkRead，幂等不重复计。
 * 空序列记 [Empty]，不除零。
 */
data class ChapterListPaneStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val priorityCount: Int = 0,
    val repeatedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "priorityCount" to priorityCount,
        "repeatedCount" to repeatedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapterListPaneStats = ChapterListPaneStats()
    }
}
