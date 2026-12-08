package io.legado.app.core.host.lotusblank

/**
 * 空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；petalZeroCount = 瓣数为零次数；
 * diameterIllegalCount = 花径非法次数；layerZeroCount = 层数为零次数。
 */
data class LotusblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val petalZeroCount: Int = 0,
    val diameterIllegalCount: Int = 0,
    val layerZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "petalZeroCount" to petalZeroCount,
        "diameterIllegalCount" to diameterIllegalCount,
        "layerZeroCount" to layerZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LotusblankStats = LotusblankStats()
    }
}
