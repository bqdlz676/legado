package io.legado.app.core.host.remindfreq

/**
 * 频率评估统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒绝数 = 本包当前无拒绝支路，字段保留口径对齐；
 * - 非法数 = 未来时刻 / 负时刻被剔除的条数（判据①②）；
 * - 排除数 = 早于 7 天窗口被剔除的条数；
 * - 保留数 = 进入分桶的有效打开条数；
 * - 成功数 = 被接受并改了状态的事件。
 */
data class RemindfreqStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val excludedCount: Int = 0,
    val keptCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "excludedCount" to excludedCount,
        "keptCount" to keptCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RemindfreqStats = RemindfreqStats()
    }
}
