package io.legado.app.core.host.tocmark2

/**
 * 章节定位统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 下标越界或目标不存在被拒的
 * 次数；invalidCount = 父级引用断裂被拔为根级的行数；clampedCount 本包语义下恒为 0，
 * 保留字段位以对齐统计契约；expandedCount = 折叠祖先被展开的切换次数；
 * degradedCount = 本轮数据被降级（父链断裂）的事件次数。
 */
data class TocMark2Stats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val expandedCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "expandedCount" to expandedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: TocMark2Stats = TocMark2Stats()
    }
}
