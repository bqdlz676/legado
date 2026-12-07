package io.legado.app.core.host.brightauto

/**
 * 昼夜调度统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 时刻越界或日出不早于日落；钳制数 = 当前分钟被边界钳回的次数；
 * 夜间数 / 过渡期数各计一次；成功数 = 被接受并改了状态的事件。
 */
data class BrightautoStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val nightCount: Int = 0,
    val transitionCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "nightCount" to nightCount,
        "transitionCount" to transitionCount,
        "successCount" to successCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BrightautoStats = BrightautoStats()
    }
}
