package io.legado.app.core.host.mapbanner

/**
 * 地图旗标统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 聚焦不存在 id / Failed 挡回；
 * 过滤数 = 低倍缩放时被优先级规则挡下的旗标；钳制数 = 缩放 / 坐标越界被钳回；
 * 覆盖数 = 同 id 旧条目被新数据顶替；成功数 = 被接受并改了状态的事件。
 */
data class MapBannerStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val filteredCount: Int = 0,
    val clampedCount: Int = 0,
    val overwriteCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "filteredCount" to filteredCount,
        "clampedCount" to clampedCount,
        "overwriteCount" to overwriteCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MapBannerStats = MapBannerStats()
    }
}
