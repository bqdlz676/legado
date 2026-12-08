package io.legado.app.core.host.petalstep

/**
 * 花瓣宽幅测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 花瓣数或步长为零的空态次数；shrinkCount = 累计需缩瓣的次数；
 * petalTotal = 累计参与测算的花瓣数；widthTotal = 累计测算出的总宽。
 */
data class PetalstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val shrinkCount: Int = 0,
    val petalTotal: Int = 0,
    val widthTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "shrinkCount" to shrinkCount,
        "petalTotal" to petalTotal,
        "widthTotal" to widthTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PetalstepStats = PetalstepStats()
    }
}
