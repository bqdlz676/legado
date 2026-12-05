package io.legado.app.core.host.inkvein

/**
 * 墨脉统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready/Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 包裹数 = 负种子取绝对值；非法数 = 零种子按 1 处理；钳制数 = density / length 越界被钳回；
 * 成功数 = 被接受并改了状态的事件。
 */
data class InkveinStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val wrappedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "wrappedCount" to wrappedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkveinStats = InkveinStats()
    }
}
