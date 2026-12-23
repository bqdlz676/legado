package io.legado.app.core.host.mallowblank

/**
 * 葵纹空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态总次数；readyCount = 无空态次数；petalZeroCount = 瓣数为零次数；
 * diameterInvalidCount = 花径非法次数；flowerZeroCount = 花数为零次数。
 */
data class MallowblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val petalZeroCount: Int = 0,
    val diameterInvalidCount: Int = 0,
    val flowerZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "petalZeroCount" to petalZeroCount,
        "diameterInvalidCount" to diameterInvalidCount,
        "flowerZeroCount" to flowerZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MallowblankStats = MallowblankStats()
    }
}
