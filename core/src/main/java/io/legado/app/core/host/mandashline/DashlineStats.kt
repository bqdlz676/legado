package io.legado.app.core.host.mandashline

/**
 * 描虚线统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；configuredCount = 成功完成的配置批次；
 * paddedCount = 末段补齐到整段的批次；shortTailCount = 末段不足整段的批次；
 * rejectedCount = 非法参数或 Failed 状态下拒收的批次。空序列记 Empty，不除零。
 */
data class DashlineStats(
    val eventTotal: Int = 0,
    val configuredCount: Int = 0,
    val paddedCount: Int = 0,
    val shortTailCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "configuredCount" to configuredCount,
        "paddedCount" to paddedCount,
        "shortTailCount" to shortTailCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DashlineStats = DashlineStats()
    }
}
