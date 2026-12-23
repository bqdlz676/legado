package io.legado.app.core.host.importcheck

/**
 * 文件校验统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 通过数 / 提示通过数 / 不通过数 = 按最近一次结论归类；
 * - 可重试失败数 = 结论为 FAIL 且 retryable 的次数；
 * - 非法数 = 负字节数、首字节越界等非法入参；
 * - 拒收数 = 事件字段缺失或复位外的异常支路（预留收口）。
 */
data class ImportcheckStats(
    val eventTotal: Int = 0,
    val passCount: Int = 0,
    val warnCount: Int = 0,
    val failCount: Int = 0,
    val retryableFailCount: Int = 0,
    val invalidCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "passCount" to passCount,
        "warnCount" to warnCount,
        "failCount" to failCount,
        "retryableFailCount" to retryableFailCount,
        "invalidCount" to invalidCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ImportcheckStats = ImportcheckStats()
    }
}
