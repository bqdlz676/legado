package io.legado.app.core.host.shelfsearchfilter

/**
 * 书架搜索过滤统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 无可用条目时的非法过滤事件（本包留位）；
 * - 归一化数 = 关键字经过 trim / 空格折叠才与原文不同的次数（判据②）；
 * - 作者专配数 = AUTHOR 档位下只匹配作者的过滤轮次（判据④）；
 * - 成功数 = 被接受并改了状态的事件。
 * 本包无跳过 / 钳制 / 合并支路，对应字段位不设。
 */
data class ShelfSearchFilterStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val normalizedCount: Int = 0,
    val authorOnlyCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "normalizedCount" to normalizedCount,
        "authorOnlyCount" to authorOnlyCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无过滤」。 */
        val Empty: ShelfSearchFilterStats = ShelfSearchFilterStats()
    }
}
