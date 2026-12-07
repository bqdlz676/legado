package io.legado.app.core.host.starblank

/**
 * 空态统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 钳制数 = 角数 / 半径 / 笔宽越软区间；幂等数 = 连续相同原始输入；空态数 = 落入
 * 三类空态的检视次数；齐备数 = 输入齐备并收口的检视次数。
 */
data class StarblankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val idempotentCount: Int = 0,
    val emptyTotal: Int = 0,
    val readyTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "idempotentCount" to idempotentCount,
        "emptyTotal" to emptyTotal,
        "readyTotal" to readyTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: StarblankStats = StarblankStats()
    }
}
