package io.legado.app.core.host.peonystep

/**
 * 层径递降统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 层数为零或花径为零的空态次数；limitCount = 累计判需限层次数；
 * layerTotal = 累计参与排布的层数；petalTotal = 累计各层瓣数求和；diameterTotal = 累计外层花径像素。
 */
data class PeonystepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val limitCount: Int = 0,
    val layerTotal: Int = 0,
    val petalTotal: Int = 0,
    val diameterTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "limitCount" to limitCount,
        "layerTotal" to layerTotal,
        "petalTotal" to petalTotal,
        "diameterTotal" to diameterTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PeonystepStats = PeonystepStats()
    }
}
