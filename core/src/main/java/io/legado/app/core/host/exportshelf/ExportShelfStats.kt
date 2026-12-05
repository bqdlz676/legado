package io.legado.app.core.host.exportshelf

/**
 * 书架导出统计快照（只读累计，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空选择切换格式 / 完成导出、未知书号被拒；
 * 钳制数 = 全选超 1000 上限截断；兜底数 = 作者 null 写「佚名」的行数；
 * 转义数 = CSV 标题含逗号 / 引号完成转义的字段数；成功数 = 被接受并改了状态的事件。
 * 本包无逐出 / 覆盖 / 耗尽子集，对应键位恒为 0，保留字段位以对齐契约。
 */
data class ExportShelfStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val fallbackCount: Int = 0,
    val escapedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "fallbackCount" to fallbackCount,
        "escapedCount" to escapedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExportShelfStats = ExportShelfStats()
    }
}
