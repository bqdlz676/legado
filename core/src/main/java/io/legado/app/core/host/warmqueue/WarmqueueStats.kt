package io.legado.app.core.host.warmqueue

/**
 * 预热队列统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：
 * - 事件总数 = Host 收到的每一条事件；
 * - 调度数 = 被接受并切了批的 Dispatch 事件；
 * - 发起来数 = 各批实际切出的章号累计条数；
 * - 排空数 = 解析后待预热为空的次数；
 * - 截限数 = 并发上限超硬上限被截短的次数；
 * - 拒数 = 并发下限非法被挡回的次数；
 * - 去重条数 = 待预热列表中被重复丢弃的累计条数。
 */
data class WarmqueueStats(
    val eventTotal: Int = 0,
    val dispatchedCount: Int = 0,
    val issuedCount: Int = 0,
    val drainedCount: Int = 0,
    val clippedCount: Int = 0,
    val rejectedCount: Int = 0,
    val dedupCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "dispatchedCount" to dispatchedCount,
        "issuedCount" to issuedCount,
        "drainedCount" to drainedCount,
        "clippedCount" to clippedCount,
        "rejectedCount" to rejectedCount,
        "dedupCount" to dedupCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WarmqueueStats = WarmqueueStats()
    }
}
