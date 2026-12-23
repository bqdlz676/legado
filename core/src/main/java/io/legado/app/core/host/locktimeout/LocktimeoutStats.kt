package io.legado.app.core.host.locktimeout

/**
 * 时效判定统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；轮询数 = 仅复算不刷活动的评估；
 * 锁定数 = 进入需重锁的次数；前后台切换数 = 两类切换合计；
 * 拒数 = Failed 态下被挡回的事件；非法数 = 时钟回拨；成功数 = 宽限内评估通过。
 */
data class LocktimeoutStats(
    val eventTotal: Int = 0,
    val pollCount: Int = 0,
    val lockedCount: Int = 0,
    val backgroundSwitchCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "pollCount" to pollCount,
        "lockedCount" to lockedCount,
        "backgroundSwitchCount" to backgroundSwitchCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LocktimeoutStats = LocktimeoutStats()
    }
}
