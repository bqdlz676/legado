package io.legado.app.core.host.detailstage

/**
 * 阶段机统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒入数 = 退避未到 / Failed 态拒绝；
 * 非法数 = 不变量失守；成功数 = 被接受并收口的事件；失败数 = 进入 Failed 的次数；
 * 重试数 = 到点被接受的重试次数；降级数 = 成功收口带降级痕迹的次数。
 */
data class DetailstageStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val retryCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
        "failureCount" to failureCount,
        "retryCount" to retryCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DetailstageStats = DetailstageStats()
    }
}
