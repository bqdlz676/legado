package io.legado.app.core.host.chapterpreview

/**
 * 章节预览统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = [Select] 越界、空表上 [Next] / [Prev] 被驳回的次数（判据②）；
 * - 去重数 = 重复 index 被丢弃的条目条数（判据①）；
 * - 兜底数 = title / snippet 空白被填充的条目条数（判据④，每条至多计一次）；
 * - 空转数 = [Next] 在末尾、[Prev] 在头部未移动的次数（判据③）；
 * - 成功数 = 被接受并改了状态的事件。
 */
data class ChapterPreviewStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val dedupedCount: Int = 0,
    val filledCount: Int = 0,
    val noopCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "dedupedCount" to dedupedCount,
        "filledCount" to filledCount,
        "noopCount" to noopCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapterPreviewStats = ChapterPreviewStats()
    }
}
