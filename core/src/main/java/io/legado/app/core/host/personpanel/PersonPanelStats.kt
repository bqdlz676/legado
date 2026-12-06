package io.legado.app.core.host.personpanel

/**
 * 人物面板统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐 §5 统计契约，按本包取子集）：eventTotal = Host 收到的每一条事件；
 * rejectedCount 本包无拒收支路，恒为 0；invalidCount = Select / FilterRelation
 * 目标不存在的次数；dedupedCount = 别名重复被合并、只记一次的条数；clampedCount =
 * 末章小于首章被钳成相等的人数；missingChapterCount = 首章或末章缺失的人数。
 */
data class PersonPanelStats(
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
        val Empty: PersonPanelStats = PersonPanelStats()
    }
}
