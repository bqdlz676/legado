package io.legado.app.core.host.tabstack2

/**
 * 页签堆叠统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；排布数 = 被接受并改了堆叠的事件；
 * 遮挡数 = 单次排布中被压到可见宽度 0 的页签累计次数；降级数 = 出现零宽遮挡的排布次数；
 * 拒绝数 = 空态 / Failed 下被挡回的动作；非法数 = 宽度或选中下标越界。
 */
data class Tabstack2Stats(
    val eventTotal: Int = 0,
    val arrangeCount: Int = 0,
    val hiddenCount: Int = 0,
    val degradedCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "arrangeCount" to arrangeCount,
        "hiddenCount" to hiddenCount,
        "degradedCount" to degradedCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Tabstack2Stats = Tabstack2Stats()
    }
}
