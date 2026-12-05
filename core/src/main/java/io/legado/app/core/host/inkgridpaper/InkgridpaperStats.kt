package io.legado.app.core.host.inkgridpaper

/**
 * 稿纸格统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 无尺寸时显式置 true 被挡回；
 * 钳制数 = 行列 / 线宽越界被钳回；压制数 = 行列积超 1200 自动隐藏格线；
 * 成功数 = 被接受并改了状态的事件。本包无去重 / 丢弃支路，对应字段不设。
 */
data class InkgridpaperStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val suppressedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "suppressedCount" to suppressedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkgridpaperStats = InkgridpaperStats()
    }
}
