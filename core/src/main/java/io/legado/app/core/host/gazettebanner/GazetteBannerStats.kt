package io.legado.app.core.host.gazettebanner

/**
 * 邸报横标统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 非有限 delta / Failed 下被挡回的动作；
 * 非法数 = 期号 <1 回落 1；截断数 = 标题超 28 字被截断；兜底数 = 印鉴空白补「未钤」；
 * 空转数 = 无期号时跑马灯未改偏移；成功数 = 被接受并改了状态的事件。
 */
data class GazetteBannerStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val truncatedCount: Int = 0,
    val filledCount: Int = 0,
    val noopCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "truncatedCount" to truncatedCount,
        "filledCount" to filledCount,
        "noopCount" to noopCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GazetteBannerStats = GazetteBannerStats()
    }
}
