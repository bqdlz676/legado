package io.legado.app.core.host.prefetchbudget

/**
 * 预取预算分配统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 分配批次 = 被接受并产出档位结论的 Allocate 事件；
 * - 降级次数 = 落入紧张 / 告急档的批次；
 * - 最近章数上限 = 最近一次分配给出的 chapterCap；
 * - 拒数 = 内存输入非法被挡回的次数。
 */
data class PrefetchbudgetStats(
    val eventTotal: Int = 0,
    val allocatedCount: Int = 0,
    val degradedCount: Int = 0,
    val lastCap: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "allocatedCount" to allocatedCount,
        "degradedCount" to degradedCount,
        "lastCap" to lastCap,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PrefetchbudgetStats = PrefetchbudgetStats()
    }
}
