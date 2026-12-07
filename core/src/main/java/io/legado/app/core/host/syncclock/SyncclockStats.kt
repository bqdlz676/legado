package io.legado.app.core.host.syncclock

/** 时钟对齐统计只读快照（累计计数，不参与状态判定）。 */
data class ClockStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val alignedCount: Int = 0,
    val driftedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "alignedCount" to alignedCount,
        "driftedCount" to driftedCount,
    )

    companion object {
        val Empty: ClockStats = ClockStats()
    }
}
