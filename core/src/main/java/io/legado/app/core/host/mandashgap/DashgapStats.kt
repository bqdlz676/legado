package io.legado.app.core.host.mandashgap

/**
 * 间隙粘连统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；assessCount = 成功完成的评估批次；
 * stuckCount = 判为粘连的批次；clearCount = 判为间隙充裕的批次；
 * rejectedCount = 非法参数或 Failed 状态下拒收的批次。空序列记 Empty，不除零。
 */
data class DashgapStats(
    val eventTotal: Int = 0,
    val assessCount: Int = 0,
    val stuckCount: Int = 0,
    val clearCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "assessCount" to assessCount,
        "stuckCount" to stuckCount,
        "clearCount" to clearCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DashgapStats = DashgapStats()
    }
}
