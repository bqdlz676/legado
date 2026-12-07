package io.legado.app.core.host.inkcite

/**
 * 坐标反查统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = Failed 态下查询、空索引
 * 查询被拒的次数；queryCount = 实际完成的反查次数；missCount = 空索引下的查询次数；
 * rejectedCount = 点列为空未入索引的笔画数；clampedCount = 位置被收进 0 / 1000 边界的次数。
 */
data class InkciteStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val queryCount: Int = 0,
    val missCount: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "queryCount" to queryCount,
        "missCount" to missCount,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: InkciteStats = InkciteStats()
    }
}
