package io.legado.app.core.host.inkdag

/**
 * 笔画接续统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 负阈值被拒的次数；
 * rejectedCount = 点列为空、无法参与接续被剔除的笔画数；chainCount = 成链条数；
 * isolatedCount = 孤立笔画条数；mergedCount = 被并入链中的笔画数（链内总笔画减去链条数）。
 */
data class InkdagStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
    val chainCount: Int = 0,
    val isolatedCount: Int = 0,
    val mergedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
        "chainCount" to chainCount,
        "isolatedCount" to isolatedCount,
        "mergedCount" to mergedCount,
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: InkdagStats = InkdagStats()
    }
}
