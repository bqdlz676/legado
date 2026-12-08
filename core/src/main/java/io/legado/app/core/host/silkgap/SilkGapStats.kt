package io.legado.app.core.host.silkgap

/**
 * 疏密均衡统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 密度为负或张力越界 0–1000；起皱数 = 判定起皱的次数；
 * 平顺数 = 密度差未起皱的次数；成功数 = 被接受并完成计算的事件；
 * 最近事件时间 = 最后一条被处置事件的 nowMs 入参。
 */
data class SilkGapStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val wrinkledCount: Int = 0,
    val balancedCount: Int = 0,
    val successCount: Int = 0,
    val lastEventMs: Long = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "eventTotal" to eventTotal.toLong(),
        "rejectedCount" to rejectedCount.toLong(),
        "invalidCount" to invalidCount.toLong(),
        "wrinkledCount" to wrinkledCount.toLong(),
        "balancedCount" to balancedCount.toLong(),
        "successCount" to successCount.toLong(),
        "lastEventMs" to lastEventMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SilkGapStats = SilkGapStats()
    }
}
