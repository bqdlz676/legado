package io.legado.app.core.host.inkripple

/**
 * 墨滴涟漪统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = Tick 时间回退；钳制数 = 坐标越界被钳回；让位数 = 超容量最早下岗；
 * 到寿数 = 超 lifeMs 在 Tick 回收；防抖数 = 同毫秒重复落点被顶替；
 * 成功数 = 被接受并改了状态的事件。
 */
data class InkRippleStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val displacedCount: Int = 0,
    val expiredCount: Int = 0,
    val debouncedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "displacedCount" to displacedCount,
        "expiredCount" to expiredCount,
        "debouncedCount" to debouncedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkRippleStats = InkRippleStats()
    }
}
