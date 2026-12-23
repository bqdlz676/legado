package io.legado.app.core.host.gridshift

/**
 * 格线粗细统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；成功数 = 被接受并改了状态的事件；
 * 清爽数 = 落在 Ready 且未糊格的事件；糊格数 = 进入 Degraded 的事件；
 * 失败数 = 粗为负 / 边长非法 / 内径相吞；拒数 = Failed 下被挡回的动作。
 */
data class GridshiftStats(
    val eventTotal: Int = 0,
    val successCount: Int = 0,
    val cleanCount: Int = 0,
    val smudgedCount: Int = 0,
    val failedCount: Int = 0,
    val rejectedCount: Int = 0
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "successCount" to successCount,
        "cleanCount" to cleanCount,
        "smudgedCount" to smudgedCount,
        "failedCount" to failedCount,
        "rejectedCount" to rejectedCount
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GridshiftStats = GridshiftStats()
    }
}
