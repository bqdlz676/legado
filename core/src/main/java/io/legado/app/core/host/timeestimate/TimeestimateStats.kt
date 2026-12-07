package io.legado.app.core.host.timeestimate

/**
 * 全书剩余时长估算统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 估算批次 = 被接受并产出结论的 Estimate 事件；
 * - 粗估批次 = 落 Degraded 的 Estimate 事件次数；
 * - 累计剩余秒数 = 最近一次结论的预计剩余秒数；
 * - 拒数 = 速度或字数非法被挡回的次数。
 */
data class TimeestimateStats(
    val eventTotal: Int = 0,
    val estimateCount: Int = 0,
    val looseCount: Int = 0,
    val rejectedCount: Int = 0,
    val totalRemainingSeconds: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "estimateCount" to estimateCount,
        "looseCount" to looseCount,
        "rejectedCount" to rejectedCount,
        "totalRemainingSeconds" to totalRemainingSeconds,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TimeestimateStats = TimeestimateStats()
    }
}
