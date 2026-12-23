package io.legado.app.core.host.highlightmerge

/**
 * 高亮合并统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 非法区间被丢弃的条数；
 * mergedSpanCount = 吸收了 ≥2 条原始高亮的合并区间数；absorbedCount = 被并入他段的高亮条数；
 * spanCount = 合并后剩余的区间总数。
 */
data class HighlightmergeStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val mergedSpanCount: Int = 0,
    val absorbedCount: Int = 0,
    val spanCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "mergedSpanCount" to mergedSpanCount,
        "absorbedCount" to absorbedCount,
        "spanCount" to spanCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HighlightmergeStats = HighlightmergeStats()
    }
}
