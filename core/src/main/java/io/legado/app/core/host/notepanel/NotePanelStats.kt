package io.legado.app.core.host.notepanel

/**
 * 笔记面板统计快照（只读累计，不参与状态判定）。
 *
 * 口径（本包子集）：
 * - eventTotal：Host 收到的每一条事件；
 * - rejectedCount：被拒绝的事件（未知 id / 重复消费跳转等）；
 * - invalidCount：入参非法落 Failed 的次数（本包预留，恒 0）；
 * - clampedCount：越界钳制次数（本包预留，恒 0）；
 * - mergedCount：同章节重复 charOffset 合并掉的条目数。
 *
 * 同批另外两包（pageturneffect / bookshelfedit）各自取自己的统计子集，键名稳定。
 */
data class NotePanelStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val mergedCount: Int = 0,
) {

    /** 只读快照：键名稳定，不随实现漂移。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "mergedCount" to mergedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: NotePanelStats = NotePanelStats()
    }
}
