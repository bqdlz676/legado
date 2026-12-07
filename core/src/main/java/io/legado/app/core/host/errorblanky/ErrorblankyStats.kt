package io.legado.app.core.host.errorblanky

/**
 * 兜底装配统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 装配总数 = Host 收到的每一条 Assemble；
 * - 四类计数 = 按兜底情形分别累加；
 * - 上报建议数 = 非透传情形给出上报建议的次数；
 * - 重复数 = 与上一条情形相同的次数；
 * - 忽略数 = Dismiss 被接受的次数。
 */
data class ErrorblankyStats(
    val assembledTotal: Int = 0,
    val unclassifiedCount: Int = 0,
    val missingCodeCount: Int = 0,
    val emptyMessageCount: Int = 0,
    val passCount: Int = 0,
    val reportCount: Int = 0,
    val repeatCount: Int = 0,
    val dismissedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "assembledTotal" to assembledTotal,
        "unclassifiedCount" to unclassifiedCount,
        "missingCodeCount" to missingCodeCount,
        "emptyMessageCount" to emptyMessageCount,
        "passCount" to passCount,
        "reportCount" to reportCount,
        "repeatCount" to repeatCount,
        "dismissedCount" to dismissedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ErrorblankyStats = ErrorblankyStats()
    }
}
