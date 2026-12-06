package io.legado.app.core.host.searchresult

/**
 * 搜索结果统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 翻页到底被拒；非法数 = 章节序号 /
 * 偏移为负被丢弃的命中；钳制数保留字段位对齐三包契约；去重数 = 同键重复投递被合并的次数；
 * 成功数 = 被接受并改了状态的填充 / 翻页动作。
 */
data class SearchResultStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val dedupedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "dedupedCount" to dedupedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SearchResultStats = SearchResultStats()
    }
}
