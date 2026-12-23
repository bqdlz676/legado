package io.legado.app.core.host.shelfbookend

/**
 * 书挡统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 钳制数 = 书厚越出 [3, 60] mm 被钳回的本数；落挡数 = 累计越过 300mm 时落下的书挡数；
 * 裁减数 = 书挡超 4 个后被丢掉的末端之外个数；非法数 = 非有限浮点输入落 Failed 的次数；
 * 成功数 = 被接受并改了状态的事件。
 */
data class ShelfbookendStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val placedCount: Int = 0,
    val trimmedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "placedCount" to placedCount,
        "trimmedCount" to trimmedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfbookendStats = ShelfbookendStats()
    }
}
