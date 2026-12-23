package io.legado.app.core.host.timeread

/**
 * 单章阅读时长估算统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 估算批次 = 被接受并产出结论的 Estimate 事件；
 * - 粗估条数 = 落 Degraded 的批次所包含章节数；
 * - 累计秒数 = 最近一批各章预计读完秒数之和；
 * - 拒数 = 速度非法或字数为负被挡回的次数。
 */
data class TimereadStats(
    val eventTotal: Int = 0,
    val estimatedCount: Int = 0,
    val coarseCount: Int = 0,
    val rejectedCount: Int = 0,
    val totalSeconds: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "estimatedCount" to estimatedCount,
        "coarseCount" to coarseCount,
        "rejectedCount" to rejectedCount,
        "totalSeconds" to totalSeconds,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TimereadStats = TimereadStats()
    }
}
