package io.legado.app.core.host.importstage

/**
 * 导入阶段机统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 推进数 = 合法阶段跃迁成功的次数；
 * - 可重试失败数 = 判 RETRYABLE 的 StageFail 次数；
 * - 致命失败数 = 判 FATAL 的 StageFail 次数；
 * - 拒收数 = 事件作用阶段与当前阶段不符；
 * - 非法数 = 空文件名 / 负字节数 / 负章节数等非法入参；
 * - 重试数 = Retry 事件被接受的次数。
 */
data class ImportstageStats(
    val eventTotal: Int = 0,
    val acceptedCount: Int = 0,
    val retryableFailCount: Int = 0,
    val fatalFailCount: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val retryCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "acceptedCount" to acceptedCount,
        "retryableFailCount" to retryableFailCount,
        "fatalFailCount" to fatalFailCount,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "retryCount" to retryCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ImportstageStats = ImportstageStats()
    }
}
