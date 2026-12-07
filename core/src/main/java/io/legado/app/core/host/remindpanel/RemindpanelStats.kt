package io.legado.app.core.host.remindpanel

/**
 * 提醒条目装配统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒绝数 = 空 bookKey 等被拒装配的次数（判据⑤）；
 * - 非法数 = 负未读 / 负停读天数被归零的次数（判据①②）；
 * - 封顶数 = 超上限被钳到 MAX_UNREAD / MAX_IDLE 的次数；
 * - 撤回数 = Retire 事件命中现有条目的次数；
 * - 成功数 = 被接受并改了状态的事件。
 */
data class RemindpanelStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val cappedCount: Int = 0,
    val retiredCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "cappedCount" to cappedCount,
        "retiredCount" to retiredCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RemindpanelStats = RemindpanelStats()
    }
}
