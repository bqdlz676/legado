package io.legado.app.core.host.readingspeed

/**
 * 阅读速度统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 时间回退样本与非法窗口长度被驳回的次数（判据④）；
 * - 剔除数 = 滑出窗口被剔除的样本条数（判据①）；
 * - 丢弃数 = chars ≤ 0 未入账的样本条数（判据②）；
 * - 零跨度数 = 保留样本时间跨度为 0、速率取 0 的次数（判据③）；
 * - 裁剪数 = 超 [MAX_SAMPLES] 上限丢最旧的条数（判据⑤）；
 * - 成功数 = 被接受并改了状态的事件。
 */
data class ReadingSpeedStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val prunedCount: Int = 0,
    val droppedCount: Int = 0,
    val zeroSpanCount: Int = 0,
    val trimmedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "prunedCount" to prunedCount,
        "droppedCount" to droppedCount,
        "zeroSpanCount" to zeroSpanCount,
        "trimmedCount" to trimmedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingSpeedStats = ReadingSpeedStats()
    }
}
