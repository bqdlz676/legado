package io.legado.app.core.host.shadowedge

/**
 * 圆角边影统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐本包统计契约）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 增量非正 / Failed 态挡回；
 * 非法数 = 页宽为负 / 时间戳为负；钳制数 = 半径越界被钳回；
 * 裁切数 = 测量结果需要裁切；成功数 = 被接受并改了状态的事件。
 */
data class ShadowedgeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val clippedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "clippedCount" to clippedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShadowedgeStats = ShadowedgeStats()
    }
}
