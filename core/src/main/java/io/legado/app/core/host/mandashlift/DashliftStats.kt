package io.legado.app.core.host.mandashlift

/**
 * 分段规划统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；planCount = 成功完成的规划批次；
 * fragmentedCount = 判为过碎的批次；rejectedCount = 非法参数或 Failed 状态下拒收的批次。
 * 空序列记 Empty，不除零。
 */
data class DashliftStats(
    val eventTotal: Int = 0,
    val planCount: Int = 0,
    val fragmentedCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "planCount" to planCount,
        "fragmentedCount" to fragmentedCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DashliftStats = DashliftStats()
    }
}
