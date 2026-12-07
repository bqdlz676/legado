package io.legado.app.core.host.ringblank

/**
 * 环上空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；成功数 = 被接受并改了状态的事件；
 * 非法数 = 非法输入被拒；零进度数 / 未加载数 / 越界数 / 正常数 = 各归因命中次数。
 * 本包无逐出支路。
 */
data class RingblankStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val invalidCount: Int = 0,
    val zeroCount: Int = 0,
    val notLoadedCount: Int = 0,
    val beyondCount: Int = 0,
    val normalCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "successCount" to successCount,
        "invalidCount" to invalidCount,
        "zeroCount" to zeroCount,
        "notLoadedCount" to notLoadedCount,
        "beyondCount" to beyondCount,
        "normalCount" to normalCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RingblankStats = RingblankStats()
    }
}
