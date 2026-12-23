package io.legado.app.core.host.shelfglow

/**
 * 书架柔光统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；rejectedCount = count ≤0 或选中越界拒入；
 * clampedCount = 强度越界被钳；reflowedCount = 选中切换触发全量强度重算。
 * 空序列记 Empty，不除零。
 */
data class ShelfglowStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val reflowedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "reflowedCount" to reflowedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfglowStats = ShelfglowStats()
    }
}
