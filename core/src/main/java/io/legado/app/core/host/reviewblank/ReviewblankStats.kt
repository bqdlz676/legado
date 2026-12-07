package io.legado.app.core.host.reviewblank

/**
 * 空态裁决统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 非法数 = 计数负值被钳到 0 的次数（判据④）；
 * - 断网数 = 落 OFFLINE 情形的次数（判据③）；
 * - 评分不足数 = 落 LOW_RATING 情形的次数（判据②）；
 * - 无书评数 = 落 NO_REVIEW 情形的次数（判据①）；
 * - 齐备数 = 落 READY 情形的次数；
 * - 复位数 = Reset 事件条数。
 */
data class ReviewblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val offlineCount: Int = 0,
    val lowRatingCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val resetCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "offlineCount" to offlineCount,
        "lowRatingCount" to lowRatingCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "resetCount" to resetCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReviewblankStats = ReviewblankStats()
    }
}
