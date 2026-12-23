package io.legado.app.core.host.notifybadge

/**
 * 通知角标统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 本包当前无拒绝支路，字段保留口径对齐；
 * - 封顶数 = 计数超 cap 被钳到 cap 的次数（判据①）；
 * - 自动回落数 = count 归零时 COUNT 自动回落 NONE 的次数（判据②）；
 * - 非法数 = 收到未知形态回落 NONE 的次数（判据③）；
 * - 成功数 = 被接受并改了状态的事件。
 */
data class NotifyBadgeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val cappedCount: Int = 0,
    val autoNoneCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "cappedCount" to cappedCount,
        "autoNoneCount" to autoNoneCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: NotifyBadgeStats = NotifyBadgeStats()
    }
}
