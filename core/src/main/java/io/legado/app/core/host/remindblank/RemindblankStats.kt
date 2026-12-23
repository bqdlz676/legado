package io.legado.app.core.host.remindblank

/**
 * 空态判定统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒绝数 = 本包当前无拒绝支路，字段保留口径对齐；
 * - 非法数 = 矛盾标记 / 负未读被作废的次数（判据①⑤）；
 * - 权限数 = 命中通知权限缺失支路的次数（判据③）；
 * - 空态数 = 裁决为无空态（NONE）的次数；
 * - 成功数 = 被接受并改了状态的事件。
 */
data class RemindblankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val permissionCount: Int = 0,
    val emptyCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "permissionCount" to permissionCount,
        "emptyCount" to emptyCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RemindblankStats = RemindblankStats()
    }
}
