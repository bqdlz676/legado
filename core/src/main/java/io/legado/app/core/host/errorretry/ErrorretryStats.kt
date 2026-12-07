package io.legado.app.core.host.errorretry

/**
 * 重试策略统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 规划总数 = Host 收到的每一条 Plan；
 * - 可重试数 / 不可重试数 = 按策略结论归类；
 * - 退避条目数 = 可重试策略退避序列的条目累计；
 * - 替代动作数 = 不可重试策略给兜底动作的次数；
 * - 取消数 = Cancel 被接受的次数；
 * - 重复数 = 与上一条类别相同的次数。
 */
data class ErrorretryStats(
    val plannedTotal: Int = 0,
    val retryableCount: Int = 0,
    val nonRetryableCount: Int = 0,
    val backoffEntryTotal: Int = 0,
    val fallbackCount: Int = 0,
    val canceledCount: Int = 0,
    val repeatCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "plannedTotal" to plannedTotal,
        "retryableCount" to retryableCount,
        "nonRetryableCount" to nonRetryableCount,
        "backoffEntryTotal" to backoffEntryTotal,
        "fallbackCount" to fallbackCount,
        "canceledCount" to canceledCount,
        "repeatCount" to repeatCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ErrorretryStats = ErrorretryStats()
    }
}
