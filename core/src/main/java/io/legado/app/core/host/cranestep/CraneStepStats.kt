package io.legado.app.core.host.cranestep

/**
 * 鹤姿测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 立姿高或颈长为零的空态次数；shortCount = 累计颈短次数；
 * heightTotal = 累计参与测算的立姿高；neckTotal = 累计参与测算的颈长。
 */
data class CraneStepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val shortCount: Int = 0,
    val heightTotal: Int = 0,
    val neckTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "shortCount" to shortCount,
        "heightTotal" to heightTotal,
        "neckTotal" to neckTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CraneStepStats = CraneStepStats()
    }
}
