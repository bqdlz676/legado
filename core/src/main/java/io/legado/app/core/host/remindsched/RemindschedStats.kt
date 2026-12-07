package io.legado.app.core.host.remindsched

/**
 * 调度推算统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒绝数 = 本包当前无拒绝支路，字段保留口径对齐；
 * - 非法数 = 时刻分量越界被回落默认的次数（判据①）；
 * - 滚日数 = 当日时刻已过滚到次日的次数（判据②）；
 * - 顺延数 = 落入免打扰区间被顺延到区间结束的次数（判据③）；
 * - 成功数 = 被接受并改了状态的事件。
 */
data class RemindschedStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val rolledCount: Int = 0,
    val pushedDndCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "rolledCount" to rolledCount,
        "pushedDndCount" to pushedDndCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RemindschedStats = RemindschedStats()
    }
}
