package io.legado.app.core.host.annotlist

/**
 * 批注列表统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐 §5 统计契约，按本包取子集）：eventTotal = Host 收到的每一条事件；
 * rejectedCount 本包无拒收支路，恒为 0；invalidCount = AskDelete 目标不存在、
 * ConfirmDelete 无待删项的次数；dedupedCount = 完全同 id 被合并、只保留首条的
 * 条数；clampedCount / missingChapterCount 本包无对应支路，恒为 0。
 */
data class AnnotListStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val dedupedCount: Int = 0,
    val clampedCount: Int = 0,
    val missingChapterCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "dedupedCount" to dedupedCount,
        "clampedCount" to clampedCount,
        "missingChapterCount" to missingChapterCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AnnotListStats = AnnotListStats()
    }
}
