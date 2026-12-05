package io.legado.app.core.host.readingsession

/**
 * 阅读会话统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 未开始 / 暂停态翻页、无会话 End 等被拒绝不改账的事件；
 * - 非法数 = 时间戳回退 / 负值，按 0 兜底的次数（判据⑤）；
 * - 重设定数 = Begin 收口旧开口会话的次数（判据①）；
 * - 成功数 = 被接受并改了状态的事件。
 * 本包无封顶 / 回落支路，对应字段不设。
 */
data class ReadingSessionStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val rolledCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "rolledCount" to rolledCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingSessionStats = ReadingSessionStats()
    }
}
