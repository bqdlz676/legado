package io.legado.app.core.host.tocfold

/**
 * 目录折叠统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 目标不存在被拒的 Toggle；
 * invalidCount = 非法深度被降级处置的节点数；clampedCount 本包语义下恒为 0，保留字段位
 * 以对齐三包统计契约；cycleCount = 成环后降级为根级的节点数；degradedCount = 本轮数据
 * 被降级（非法深度或成环）的事件次数。
 */
data class TocFoldStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val cycleCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "cycleCount" to cycleCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TocFoldStats = TocFoldStats()
    }
}
