package io.legado.app.core.host.shelfcoverflow

/**
 * 书架封面流统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 数据缺失被拒收的次数；
 * 非法数 = 非法列数档位次数；钳制数 = 滚动 / 区间越界被钳制次数；
 * 顺延数本包语义下恒为 0，保留字段位以对齐三包统计契约；
 * 占位数 = 封面路径缺失、以占位项占格位的条目条数。
 */
data class ShelfCoverFlowStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfCoverFlowStats = ShelfCoverFlowStats()
    }
}
