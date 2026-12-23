package io.legado.app.core.host.earblank

/**
 * 书耳空态统计只读快照（为什么这样做：累计计数与空态判定分离，Host 迁移不读统计；
 * 适用条件：壳层接线观测打点只消费 snapshot，不参与 Ready/Degraded 判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回；
 * 耳宽空态数 / 字高空态数 / 行宽空态数 = 分别命中的落空次数；幂等数 = 同规格未改状态；
 * 成功数 = 三项规格均有效；失败数 = 非法输入进 Failed。
 */
data class EarblankStats(
    val eventTotal: Int = 0,
    val blankWidthCount: Int = 0,
    val blankHeightCount: Int = 0,
    val blankLineCount: Int = 0,
    val rejectedCount: Int = 0,
    val idempotentCount: Int = 0,
    val successCount: Int = 0,
    val failedCount: Int = 0,
    val lastSeenMs: Long = 0L,
) {

    /** 只读计数快照：键名稳定，供后续接线观测打点；时间戳单列不混入整数计数表。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "blankWidthCount" to blankWidthCount,
        "blankHeightCount" to blankHeightCount,
        "blankLineCount" to blankLineCount,
        "rejectedCount" to rejectedCount,
        "idempotentCount" to idempotentCount,
        "successCount" to successCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: EarblankStats = EarblankStats()
    }
}
