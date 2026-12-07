package io.legado.app.core.host.craneweight

/**
 * 压印测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 压深或纸厚为零的空态次数；punctureCount = 累计压穿次数；
 * depthTotal = 累计参与测算的压深；paperTotal = 累计参与测算的纸厚。
 */
data class CraneWeightStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val punctureCount: Int = 0,
    val depthTotal: Int = 0,
    val paperTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "punctureCount" to punctureCount,
        "depthTotal" to depthTotal,
        "paperTotal" to paperTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CraneWeightStats = CraneWeightStats()
    }
}
