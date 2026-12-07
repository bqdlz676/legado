package io.legado.app.core.host.layoutscan

/**
 * 正文切块统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；feedLines = 完成切块的行数；
 * blankCount = 跳过的空行数；prose/quote/heading/verseCount = 四类块计数；
 * longCount = 超长行数；invalidCount = 参数非法次数。
 */
data class LayoutscanStats(
    val eventTotal: Int = 0,
    val feedLines: Int = 0,
    val blankCount: Int = 0,
    val proseCount: Int = 0,
    val quoteCount: Int = 0,
    val headingCount: Int = 0,
    val verseCount: Int = 0,
    val longCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "feedLines" to feedLines,
        "blankCount" to blankCount,
        "proseCount" to proseCount,
        "quoteCount" to quoteCount,
        "headingCount" to headingCount,
        "verseCount" to verseCount,
        "longCount" to longCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LayoutscanStats = LayoutscanStats()
    }
}
