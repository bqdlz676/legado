package io.legado.app.core.host.inkread

/**
 * 笔画重采样与简化统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 阈值为负、重采样数不足 2、
 * 点列不足 2 个被拒的次数；droppedCount = 被 Douglas-Peucker 丢掉的内点个数；
 * resampledCount = 最近一次重采样选中的点数；rejectedCount / missingCount 本包无
 * 对应支路，恒为 0。
 */
data class InkreadStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val droppedCount: Int = 0,
    val resampledCount: Int = 0,
    val rejectedCount: Int = 0,
    val missingCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "droppedCount" to droppedCount,
        "resampledCount" to resampledCount,
        "rejectedCount" to rejectedCount,
        "missingCount" to missingCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkreadStats = InkreadStats()
    }
}
