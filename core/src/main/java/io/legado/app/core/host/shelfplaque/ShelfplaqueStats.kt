package io.legado.app.core.host.shelfplaque

/**
 * 书架铭牌统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = Failed 下被挡回的动作；
 * 跳过数 = 空白分组项；钳制数 = 书数越界；截断数 = 分组名超 8 字；
 * 折叠数 = 同名分组保留书数多者；成功数 = 被接受并改了状态的事件。
 */
data class ShelfplaqueStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val droppedCount: Int = 0,
    val clampedCount: Int = 0,
    val truncatedCount: Int = 0,
    val dedupedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "droppedCount" to droppedCount,
        "clampedCount" to clampedCount,
        "truncatedCount" to truncatedCount,
        "dedupedCount" to dedupedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfplaqueStats = ShelfplaqueStats()
    }
}
