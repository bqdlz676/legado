package io.legado.app.core.host.chapterprefetch

/**
 * 章节预取统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 空态 / Failed 态下被挡回的动作，以及未知章的 Loaded / Failed；
 * - 跳过数 = 连续失败达阈值后被永久跳过的章次数（判据④）；
 * - 去重数 = 已加载 / 已在队 / 在飞 / 已跳过而未重复入队的次数（判据⑤）；
 * - 成功数 = 被接受并改了状态的事件。
 * 本包无封顶 / 丢弃 / 缺字支路，对应字段不设。
 */
data class ChapterPrefetchStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val skippedCount: Int = 0,
    val dedupedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "skippedCount" to skippedCount,
        "dedupedCount" to dedupedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapterPrefetchStats = ChapterPrefetchStats()
    }
}
