package io.legado.app.core.host.quotecopy

/**
 * 摘录复制文案统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；omittedCount = 被省略的要素项总数；
 * composeCount = 已处理的拼装请求条数；lineCount = 累计产出的文案行数。
 */
data class QuotecopyStats(
    val eventTotal: Int = 0,
    val omittedCount: Int = 0,
    val composeCount: Int = 0,
    val lineCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "omittedCount" to omittedCount,
        "composeCount" to composeCount,
        "lineCount" to lineCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: QuotecopyStats = QuotecopyStats()
    }
}
