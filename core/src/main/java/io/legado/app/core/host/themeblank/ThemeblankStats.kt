package io.legado.app.core.host.themeblank

/**
 * 主题空态兜底统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读
 * 统计；适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded
 * 判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 时刻非法或 Failed 态下被挡回；
 * 兜底数 = 一次空态被接住并给出文案键 / 兜底配色；空态条数 = 收口结果序列长度。
 * 本包无门槛钳制 / 去重支路，对应字段不设。
 */
data class ThemeblankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val fallbackCount: Int = 0,
    val blankCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "fallbackCount" to fallbackCount,
        "blankCount" to blankCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ThemeblankStats = ThemeblankStats()
    }
}
