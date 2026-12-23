package io.legado.app.core.host.scrollshadow

/**
 * 滚动投影统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；rejectedCount = 未设 max 时滚动被拒；
 * clampedCount = 偏移越界被钳；remappedCount = 上限变化后偏移按比例重映射。
 * 空序列记 Empty，不除零。
 */
data class ScrollShadowStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val remappedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "remappedCount" to remappedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ScrollShadowStats = ScrollShadowStats()
    }
}
