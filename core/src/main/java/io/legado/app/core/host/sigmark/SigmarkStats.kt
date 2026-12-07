package io.legado.app.core.host.sigmark

/**
 * 折标档位统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 帖号或页数为零的空态次数；remarkCount = 累计需重标的帖数；
 * sigTotal = 累计参与折算的帖数；pageTotal = 累计参与折算的页数。
 */
data class SigmarkStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val remarkCount: Int = 0,
    val sigTotal: Int = 0,
    val pageTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "remarkCount" to remarkCount,
        "sigTotal" to sigTotal,
        "pageTotal" to pageTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SigmarkStats = SigmarkStats()
    }
}
