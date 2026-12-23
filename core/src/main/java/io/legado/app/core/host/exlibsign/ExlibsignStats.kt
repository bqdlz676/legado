package io.legado.app.core.host.exlibsign

/**
 * 签名笔迹统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 负时间戳 / Failed 挡回；
 * 过期数 = 龄期超过 60000 ms 的批次；短笔数 = 采样点少于 2 的批次；
 * 未来戳数 = 封笔时刻晚于当前时刻的批次；成功数 = 被接受并改了状态的事件。
 */
data class ExlibsignStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val expiredCount: Int = 0,
    val shortCount: Int = 0,
    val futureCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "expiredCount" to expiredCount,
        "shortCount" to shortCount,
        "futureCount" to futureCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExlibsignStats = ExlibsignStats()
    }
}
