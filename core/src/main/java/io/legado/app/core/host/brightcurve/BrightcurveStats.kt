package io.legado.app.core.host.brightcurve

/**
 * 亮度曲线统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 参数越界或保底不小于拐点；钳制数 = 环境亮度被边界钳回的次数；
 * 抬升数 = 暗段抬升生效的次数；成功数 = 被接受并改了状态的事件。
 */
data class BrightcurveStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val boostedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "boostedCount" to boostedCount,
        "successCount" to successCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BrightcurveStats = BrightcurveStats()
    }
}
