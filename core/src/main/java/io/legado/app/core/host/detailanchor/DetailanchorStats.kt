package io.legado.app.core.host.detailanchor

/**
 * 锚点定位统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒入数 = 无章节时定位 / 非法章节号；
 * 非法数 = 不变量失守；成功数 = 被接受并改了状态的事件；钳制数 = 章节号越界被钳回；
 * 定位数 = 成功命中章节的次数。
 */
data class DetailanchorStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
    val clampedCount: Int = 0,
    val locatedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
        "clampedCount" to clampedCount,
        "locatedCount" to locatedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DetailanchorStats = DetailanchorStats()
    }
}
