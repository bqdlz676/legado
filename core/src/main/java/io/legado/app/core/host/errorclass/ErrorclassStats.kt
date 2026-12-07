package io.legado.app.core.host.errorclass

/**
 * 错误分类统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 分类总数 = Host 收到的每一条 Classify；
 * - 五类计数 = 按归类结论分别累加；
 * - 关键词数 = 错误码未登记、靠消息关键词命中的次数；
 * - 重复数 = 与上一条分类码相同的次数；
 * - 忽略数 = Dismiss 被接受的次数。
 */
data class ErrorclassStats(
    val total: Int = 0,
    val networkCount: Int = 0,
    val ruleCount: Int = 0,
    val parseCount: Int = 0,
    val fileCount: Int = 0,
    val unknownCount: Int = 0,
    val keywordCount: Int = 0,
    val repeatCount: Int = 0,
    val dismissedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "total" to total,
        "networkCount" to networkCount,
        "ruleCount" to ruleCount,
        "parseCount" to parseCount,
        "fileCount" to fileCount,
        "unknownCount" to unknownCount,
        "keywordCount" to keywordCount,
        "repeatCount" to repeatCount,
        "dismissedCount" to dismissedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ErrorclassStats = ErrorclassStats()
    }
}
