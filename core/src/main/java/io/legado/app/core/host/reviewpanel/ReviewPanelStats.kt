package io.legado.app.core.host.reviewpanel

/**
 * 评论面板统计快照（只读累计，不参与状态判定）。
 *
 * 口径（本包子集）：
 * - eventTotal：Host 收到的每一条事件；
 * - rejectedCount：被拒绝的事件（本包预留，恒 0）；
 * - clampedCount：星级越界钳到 [1,5] 的条数；
 * - fallbackCount：正文为空落入占位的条数；
 * - derivedCount：情感倾向以推导值覆盖外部传入值的条数；
 * - orderedCount：排序生效次数。
 *
 * 同批另外两包（bookdetailpane / authorpage）各自取自己的统计子集，键名稳定。
 */
data class ReviewPanelStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val fallbackCount: Int = 0,
    val derivedCount: Int = 0,
    val orderedCount: Int = 0,
) {

    /** 只读快照：键名稳定，不随实现漂移。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "fallbackCount" to fallbackCount,
        "derivedCount" to derivedCount,
        "orderedCount" to orderedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReviewPanelStats = ReviewPanelStats()
    }
}
