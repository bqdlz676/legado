package io.legado.app.core.host.butterstep

/**
 * 翅脉间距测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 脉数或翼宽为零的空态次数；denseCount = 累计判过密次数；
 * veinTotal = 累计参与测算的脉数；widthTotal = 累计参与测算的翼宽。
 */
data class ButterstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val denseCount: Int = 0,
    val veinTotal: Int = 0,
    val widthTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "denseCount" to denseCount,
        "veinTotal" to veinTotal,
        "widthTotal" to widthTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ButterstepStats = ButterstepStats()
    }
}
