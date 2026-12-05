package io.legado.app.core.host.terrainrelief

/**
 * 地形隆起统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 非有限浮点等非法输入；钳制数 = 规格 / 倾角字段被边界钳回的次数；
 * 归一数 = 方位角被归一到 [0, 360) 的次数；降层数 = 倾角超限自动降 1 层的次数；
 * 封顶数 = 网格顶点超 40000 被钳回的次数；成功数 = 被接受并改了状态的事件。
 * 本包无去重 / 逐出支路，对应字段不设。
 */
data class TerrainReliefStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val normalizedCount: Int = 0,
    val autoDownCount: Int = 0,
    val cappedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "normalizedCount" to normalizedCount,
        "autoDownCount" to autoDownCount,
        "cappedCount" to cappedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TerrainReliefStats = TerrainReliefStats()
    }
}
