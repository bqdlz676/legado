package io.legado.app.core.host.orchidstep

/**
 * 兰叶弯度统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 叶长或本宽为零的空态次数；breachCount = 累计判出框次数；
 * lengthTotal = 累计参与测算的叶长；bendTotal = 累计参与测算的弯度；widthTotal = 累计参与测算的本宽。
 */
data class OrchidStepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val breachCount: Int = 0,
    val lengthTotal: Int = 0,
    val bendTotal: Int = 0,
    val widthTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "breachCount" to breachCount,
        "lengthTotal" to lengthTotal,
        "bendTotal" to bendTotal,
        "widthTotal" to widthTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OrchidStepStats = OrchidStepStats()
    }
}
