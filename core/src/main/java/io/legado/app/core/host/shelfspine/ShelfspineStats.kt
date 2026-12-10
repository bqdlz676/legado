package io.legado.app.core.host.shelfspine

/**
 * 书架书脊统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 未设间距 / Failed 下被挡回的动作；
 * 钳制数 = 间距或倾角越界被钳回；难寻数 = 识别率低于 0.3（边沿 false→true 新进入才累计，延续难寻不重复计）；
 * 幂等数 = 连续同间距同倾角未改状态；成功数 = 被接受并改了状态的事件。
 */
data class ShelfspineStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val hardToFindCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "hardToFindCount" to hardToFindCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfspineStats = ShelfspineStats()
    }
}
