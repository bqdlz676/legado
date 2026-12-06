package io.legado.app.core.host.pagestack

/**
 * 页堆统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 覆盖数 = 同 slot 后到覆盖先到；兜底数 = 空白标题填「未命名页」；
 * 挤出数 = 超 6 页上限被逐出的最老页；钳制数 = 纵深越界被钳回 [0,6]；
 * 成功数 = 被接受并改了状态的事件。
 */
data class PagestackStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val overwriteCount: Int = 0,
    val filledCount: Int = 0,
    val evictedCount: Int = 0,
    val clampedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "overwriteCount" to overwriteCount,
        "filledCount" to filledCount,
        "evictedCount" to evictedCount,
        "clampedCount" to clampedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PagestackStats = PagestackStats()
    }
}
