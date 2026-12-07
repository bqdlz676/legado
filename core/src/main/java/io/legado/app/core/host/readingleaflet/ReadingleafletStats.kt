package io.legado.app.core.host.readingleaflet

/**
 * 单页装填统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 版式越界、缺版式的次数；
 * wrappedParagraphCount = 折行超过首行容量的段落数；paragraphCount = 最近一趟收录段落数；
 * pageCount = 最近一趟装填出的页数；tailLineTotal = 各页留白行数合计；rejectedCount
 * 本包无拒收支路，恒 0。
 */
data class ReadingleafletStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val wrappedParagraphCount: Int = 0,
    val paragraphCount: Int = 0,
    val pageCount: Int = 0,
    val tailLineTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "wrappedParagraphCount" to wrappedParagraphCount,
        "paragraphCount" to paragraphCount,
        "pageCount" to pageCount,
        "tailLineTotal" to tailLineTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingleafletStats = ReadingleafletStats()
    }
}
