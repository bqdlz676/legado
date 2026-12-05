package io.legado.app.core.host.booksummary

/**
 * 摘要统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = meta 为 null 时 [SetAbstract] / [SetCover] 被驳回的次数（判据⑤）；
 * - 截断数 = 简介超 [ABSTRACT_MAX_LEN] 字被截断的次数（判据①）；
 * - 空白数 = 简介输入为空白、落成空串的次数（判据②）；
 * - 非法数 = 字数负数 / 状态非法被回落的次数（判据③④，按字段逐条累计）；
 * - 成功数 = 被接受并改了状态的事件。
 * 本包无跳过 / 去重 / 裁剪支路，对应字段不设。
 */
data class BookSummaryStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val truncatedCount: Int = 0,
    val blankCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "truncatedCount" to truncatedCount,
        "blankCount" to blankCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BookSummaryStats = BookSummaryStats()
    }
}
