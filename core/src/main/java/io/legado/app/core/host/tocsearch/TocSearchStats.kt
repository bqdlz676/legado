package io.legado.app.core.host.tocsearch

/**
 * 目录搜索统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 无命中时 Next / Prev 被拒的次数；
 * 回绕数 = 游标在命中环上首尾相接的次数；命中累计 = 各次 Search 命中条目数之和；
 * 成功数 = 被接受并落定的搜索 / 导航动作。
 */
data class TocSearchStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val wrappedCount: Int = 0,
    val hitCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "wrappedCount" to wrappedCount,
        "hitCount" to hitCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TocSearchStats = TocSearchStats()
    }
}
