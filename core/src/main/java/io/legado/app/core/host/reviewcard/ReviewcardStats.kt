package io.legado.app.core.host.reviewcard

/**
 * 短评卡片装配统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒绝数 = 空 reviewKey / 空正文等被拒装配的次数（判据⑤）；
 * - 非法数 = 负星级 / 负时长被归零侧钳制的次数（判据②③）；
 * - 封顶数 = 星级超 5 / 时长超 MAX_MIN 被钳到上限的次数；
 * - 截断数 = 正文超 MAX_CHARS 被截断的次数（判据①）；
 * - 撤回数 = Retire 事件命中现有卡片的次数；
 * - 成功数 = 被接受并进了序列的卡片。
 */
data class ReviewcardStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val cappedCount: Int = 0,
    val truncatedCount: Int = 0,
    val retiredCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "cappedCount" to cappedCount,
        "truncatedCount" to truncatedCount,
        "retiredCount" to retiredCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReviewcardStats = ReviewcardStats()
    }
}
