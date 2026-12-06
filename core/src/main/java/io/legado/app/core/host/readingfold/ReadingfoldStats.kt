package io.legado.app.core.host.readingfold

/**
 * 折页阅读统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 总行数 ≤0 / Failed 挡回；
 * 非法数 = 内部不变量失守；钳制数 = 折位数越界被钳回；
 * 翻折数 = 左右两栏交换；重映射数 = 总行数变化触发两栏按比例重算；
 * 成功数 = 被接受并改了状态的事件。
 */
data class ReadingfoldStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val flippedCount: Int = 0,
    val remappedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "flippedCount" to flippedCount,
        "remappedCount" to remappedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingfoldStats = ReadingfoldStats()
    }
}
