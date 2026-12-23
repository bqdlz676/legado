package io.legado.app.core.host.reviewscore

/**
 * 评分聚合统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件（单条 / 整批 / 复位各计一）；
 * - 越界数 = 星级 <1 或 >5 被剔出聚合的条目数（判据③）；
 * - 接受数 = 进入聚合的有效星级条数（判据④）；
 * - 批次数 = AddAll 整批事件的条数；
 * - 复位数 = Reset 事件条数。
 */
data class ReviewscoreStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val acceptedCount: Int = 0,
    val batchCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "acceptedCount" to acceptedCount,
        "batchCount" to batchCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReviewscoreStats = ReviewscoreStats()
    }
}
