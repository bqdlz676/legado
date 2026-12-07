package io.legado.app.core.host.wmarkfade

/**
 * 衰减统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；成功数 = 被接受并折算的事件；拒绝数 = 空态 / Failed 下被挡回；
 * 钳制数 = 越界被钳回区间；幂等数 = 连续同参未改状态；低读数 = 不透明度低于 120 的次数；非法数 = 入参越界进 Failed。
 */
data class WmarkfadeStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val idempotentCount: Int = 0,
    val lowReadCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "successCount" to successCount,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "idempotentCount" to idempotentCount,
        "lowReadCount" to lowReadCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WmarkfadeStats = WmarkfadeStats()
    }
}
