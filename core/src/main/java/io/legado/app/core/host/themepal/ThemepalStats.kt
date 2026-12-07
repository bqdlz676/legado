package io.legado.app.core.host.themepal

/**
 * 主题五色位统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读
 * 统计；适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded
 * 判定）。
 *
 * 口径（对齐四包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 基色 / 已给色位非法被挡回；
 * 派生补足数 = 一次配色里缺项被基色派生填掉的套数；成功数 = 被接受并改了状态的
 * 配色；配色数 = 收口结果条数。本包无去重支路，对应字段不设。
 */
data class ThemepalStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val derivedFillCount: Int = 0,
    val successCount: Int = 0,
    val paletteCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "derivedFillCount" to derivedFillCount,
        "successCount" to successCount,
        "paletteCount" to paletteCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ThemepalStats = ThemepalStats()
    }
}
