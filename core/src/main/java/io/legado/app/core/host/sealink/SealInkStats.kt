package io.legado.app.core.host.sealink

/**
 * 叠色统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = Failed 态挡回的事件；
 * invalidCount = 色值非法次数；clampedCount = 覆率越界夹紧次数；
 * darkCount = 叠加后偏暗次数；brightenCount = 需提亮次数；
 * successCount = 被接受并改了状态的事件。
 */
data class SealInkStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val darkCount: Int = 0,
    val brightenCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "darkCount" to darkCount,
        "brightenCount" to brightenCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SealInkStats = SealInkStats()
    }
}
