package io.legado.app.core.host.inkwashsky

/**
 * 水墨天幕统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 非法增量 / Failed 下被挡回的动作；
 * 去重数 = 重复 depth 被丢弃的层；钳制数 = ink / speed / tint 越界被钳回；
 * 推进数 = 空层状态下仍推进相位的次数；成功数 = 被接受并改了状态的事件。
 */
data class InkwashedSkyStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val dedupedCount: Int = 0,
    val clampedCount: Int = 0,
    val advancingCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "dedupedCount" to dedupedCount,
        "clampedCount" to clampedCount,
        "advancingCount" to advancingCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkwashedSkyStats = InkwashedSkyStats()
    }
}
