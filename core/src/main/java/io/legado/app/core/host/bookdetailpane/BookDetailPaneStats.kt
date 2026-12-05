package io.legado.app.core.host.bookdetailpane

/**
 * 书籍详情面板统计快照（只读累计，不参与状态判定）。
 *
 * 口径（本包子集）：
 * - eventTotal：Host 收到的每一条事件；
 * - rejectedCount：被拒绝的事件（未知字段 / 占位字段复制等）；
 * - clampedCount：越界钳制次数（本包预留，恒 0）；
 * - fallbackCount：落入未知占位的字段条数；
 * - overwriteCount：重复 key 后写覆盖掉的字段条数。
 *
 * 同批另外两包（reviewpanel / authorpage）各自取自己的统计子集，键名稳定。
 */
data class BookDetailPaneStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val fallbackCount: Int = 0,
    val overwriteCount: Int = 0,
) {

    /** 只读快照：键名稳定，不随实现漂移。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "fallbackCount" to fallbackCount,
        "overwriteCount" to overwriteCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BookDetailPaneStats = BookDetailPaneStats()
    }
}
