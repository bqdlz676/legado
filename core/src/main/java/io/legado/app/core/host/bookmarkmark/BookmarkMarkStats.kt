package io.legado.app.core.host.bookmarkmark

/**
 * 书签增删统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 达上限被拒的 Add 与
 * 装载溢出丢弃的条数；invalidCount = 删除 / 改备注目标不存在的次数；clampedCount =
 * 备注超长被截断的次数；dedupedCount = 同位置重复书签被合并覆盖的条数；degradedCount
 * = 本轮数据有重复已合并的事件次数。
 */
data class BookmarkMarkStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val dedupedCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "dedupedCount" to dedupedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BookmarkMarkStats = BookmarkMarkStats()
    }
}
