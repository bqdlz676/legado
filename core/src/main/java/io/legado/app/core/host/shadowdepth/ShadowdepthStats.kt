package io.legado.app.core.host.shadowdepth

/**
 * 层深投影统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐本包统计契约）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 增量非正 / Failed 态挡回；
 * 非法数 = 时间戳为负；钳制数 = 层深越界被钳回；降级数 = 方向缺失兜底；
 * 成功数 = 被接受并改了状态的事件。
 */
data class ShadowdepthStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val degradedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "degradedCount" to degradedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShadowdepthStats = ShadowdepthStats()
    }
}
