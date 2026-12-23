package io.legado.app.core.host.errorcopy

/**
 * 错误文案统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 装配总数 = Host 收到的每一条 Compose；
 * - 首次 / 二次 / 三次及以后 = 按重试次数分桶；
 * - 换源建议数 = 第三次起附带换源建议的次数；
 * - 非法次数 = 重试次数小于 1、按首次兜底的次数；
 * - 重复数 = 与上一条类别与次数均相同的次数；
 * - 忽略数 = Dismiss 被接受的次数。
 */
data class ErrorcopyStats(
    val composedTotal: Int = 0,
    val firstCount: Int = 0,
    val secondCount: Int = 0,
    val laterCount: Int = 0,
    val switchSourceCount: Int = 0,
    val invalidAttemptCount: Int = 0,
    val repeatCount: Int = 0,
    val dismissedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "composedTotal" to composedTotal,
        "firstCount" to firstCount,
        "secondCount" to secondCount,
        "laterCount" to laterCount,
        "switchSourceCount" to switchSourceCount,
        "invalidAttemptCount" to invalidAttemptCount,
        "repeatCount" to repeatCount,
        "dismissedCount" to dismissedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ErrorcopyStats = ErrorcopyStats()
    }
}
