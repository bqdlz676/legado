package io.legado.app.core.host.importfail

/**
 * 失败归因统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 归因总数 = Host 收到的每一条 Attribute；
 * - 可重试数 / 不可重试数 = 按归因结论的 retryable 归类；
 * - 未知码数 = 未登记进映射表、兜底到 UNKNOWN 的次数；
 * - 重复数 = 与上一条归因码相同的次数；
 * - 忽略数 = Dismiss 被接受的次数。
 */
data class ImportfailStats(
    val attributedTotal: Int = 0,
    val retryableCount: Int = 0,
    val fatalCount: Int = 0,
    val unknownCodeCount: Int = 0,
    val repeatCount: Int = 0,
    val dismissedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "attributedTotal" to attributedTotal,
        "retryableCount" to retryableCount,
        "fatalCount" to fatalCount,
        "unknownCodeCount" to unknownCodeCount,
        "repeatCount" to repeatCount,
        "dismissedCount" to dismissedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ImportfailStats = ImportfailStats()
    }
}
