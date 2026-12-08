package io.legado.app.core.host.thumbgap

/**
 * 行程映射统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 配置非法次数；
 * clampedCount = 页号或落点越界被夹紧次数；mapCount = 页码映射次数；
 * landCount = 落点换算次数；edgeCount = 命中 0 或 1000 端点次数。
 */
data class ThumbgapStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val mapCount: Int = 0,
    val landCount: Int = 0,
    val edgeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "mapCount" to mapCount,
        "landCount" to landCount,
        "edgeCount" to edgeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ThumbgapStats = ThumbgapStats()
    }
}
