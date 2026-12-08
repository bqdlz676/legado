package io.legado.app.core.host.peonyblank

/**
 * 空态巡检统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 三种空态的累计次数；singleCount = 累计单瓣降级次数；
 * petalTotal = 累计巡检瓣数；diameterTotal = 累计巡检花径像素；layerTotal = 累计巡检层数。
 */
data class PeonyblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val singleCount: Int = 0,
    val petalTotal: Int = 0,
    val diameterTotal: Int = 0,
    val layerTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "singleCount" to singleCount,
        "petalTotal" to petalTotal,
        "diameterTotal" to diameterTotal,
        "layerTotal" to layerTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PeonyblankStats = PeonyblankStats()
    }
}
