package io.legado.app.core.host.readpos

/**
 * 阅读位置统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐 §5 三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 章末 / 章首被边界挡回的翻页；非法数 =
 * 空态翻页、非法跳页、非法章节输入；钳制数 = 位置被钳在合法边界内的次数；成功数 =
 * 被接受并改了状态的事件。本包无去重 / 逐出支路，对应字段不设。
 */
data class ReadPosStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadPosStats = ReadPosStats()
    }
}
