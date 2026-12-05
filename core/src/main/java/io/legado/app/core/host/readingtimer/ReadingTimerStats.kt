package io.legado.app.core.host.readingtimer

/**
 * 阅读计时统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 后台态重复 Background、开口已关闭时的非法收口；
 * - 封顶数 = 单次会话超出 4 小时而被截掉的次数（判据③）；
 * - 丢弃数 = 不足 30 秒、未入账的片段次数（判据④）；
 * - 成功数 = 被接受并改了状态的事件。
 * 本包无跳过 / 去重 / 缺字支路，对应字段不设。
 */
data class ReadingTimerStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val cappedCount: Int = 0,
    val droppedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "cappedCount" to cappedCount,
        "droppedCount" to droppedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingTimerStats = ReadingTimerStats()
    }
}
