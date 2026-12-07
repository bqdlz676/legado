package io.legado.app.core.host.wmarkpos

/**
 * 落点统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；成功数 = 被接受并算出落点的事件；拒绝数 = 空态 / Failed / 越界序号被挡回；
 * 钳制数 = 负间距或负边距被钳到 0；幂等数 = 连续同参未改状态；出界数 = 落点不在安全区的次数；非法数 = 入参越界进 Failed。
 */
data class WmarkposStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val idempotentCount: Int = 0,
    val outsideCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "successCount" to successCount,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "idempotentCount" to idempotentCount,
        "outsideCount" to outsideCount,
        "invalidCount" to invalidCount,
    )

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WmarkposStats = WmarkposStats()
    }
}
