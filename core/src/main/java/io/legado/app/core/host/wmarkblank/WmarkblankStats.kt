package io.legado.app.core.host.wmarkblank

/**
 * 空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；常规数 = 判定可展示的次数；画布过小 / 间距为零 / 透明度为零
 * 各计一次空态；拒绝数 = 空态 / Failed 下被挡回；幂等数 = 连续同参未改状态；非法数 = 入参越界进 Failed。
 */
data class WmarkblankStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val tooSmallCount: Int = 0,
    val gapZeroCount: Int = 0,
    val alphaZeroCount: Int = 0,
    val rejectedCount: Int = 0,
    val idempotentCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "tooSmallCount" to tooSmallCount,
        "gapZeroCount" to gapZeroCount,
        "alphaZeroCount" to alphaZeroCount,
        "rejectedCount" to rejectedCount,
        "idempotentCount" to idempotentCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WmarkblankStats = WmarkblankStats()
    }
}
