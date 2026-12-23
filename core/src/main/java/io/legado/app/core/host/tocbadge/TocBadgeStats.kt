package io.legado.app.core.host.tocbadge

/**
 * 目录徽标统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount 本包语义下恒为 0；
 * invalidCount = 刷新不存在卷的次数；clampedCount = 未读章数为负被钳到 0 的次数；
 * dedupedCount 本包语义下恒为 0；degradedCount = 含非法章数（负总章数）的装载轮次；
 * lastEventMs = 最近事件时刻入参。
 */
data class TocBadgeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val dedupedCount: Int = 0,
    val degradedCount: Int = 0,
    val lastEventMs: Long = 0L,
) {

    /** 只读快照：计数字段键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "dedupedCount" to dedupedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TocBadgeStats = TocBadgeStats()
    }
}
