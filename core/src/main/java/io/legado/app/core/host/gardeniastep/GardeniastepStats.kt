package io.legado.app.core.host.gardeniastep

/**
 * 栀子纹圈层排布统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 圈数/圈径为零次数；degradedCount = 超圈需限圈次数；readyCount = 排布正常次数；
 * countZeroCount = 圈数为零次数；diameterZeroCount = 圈径为零次数；capCount = 触发限圈提示次数。
 */
data class GardeniastepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val countZeroCount: Int = 0,
    val diameterZeroCount: Int = 0,
    val capCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "countZeroCount" to countZeroCount,
        "diameterZeroCount" to diameterZeroCount,
        "capCount" to capCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: GardeniastepStats = GardeniastepStats()
    }
}
