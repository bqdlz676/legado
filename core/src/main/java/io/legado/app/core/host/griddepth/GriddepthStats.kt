package io.legado.app.core.host.griddepth

/**
 * 压深纸厚统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；成功数 = 被接受并改了状态的事件；
 * 安全数 = 落在 Ready 且未压穿的事件；压穿数 = 进入 Degraded 的事件；
 * 失败数 = 压深为负 / 纸厚非法 / 穿透整张纸；拒数 = Failed 下被挡回的动作。
 */
data class GriddepthStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val safeCount: Int = 0,
    val piercedCount: Int = 0,
    val failedCount: Int = 0,
    val rejectedCount: Int = 0
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "successCount" to successCount,
        "safeCount" to safeCount,
        "piercedCount" to piercedCount,
        "failedCount" to failedCount,
        "rejectedCount" to rejectedCount
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GriddepthStats = GriddepthStats()
    }
}
