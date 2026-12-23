package io.legado.app.core.host.mapzoom

/**
 * 地图缩放统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的手势；
 * 非法数 = 非有限倍率 / 非法手势输入；钳制数 = 缩放级或焦点被边界钳回的次数；
 * 吸附数 = 抬手后吸附到档位的次数；成功数 = 被接受并改了状态的事件。
 * 本包无去重 / 逐出支路，对应字段不设。
 */
data class MapZoomStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val snappedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "snappedCount" to snappedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MapZoomStats = MapZoomStats()
    }
}
