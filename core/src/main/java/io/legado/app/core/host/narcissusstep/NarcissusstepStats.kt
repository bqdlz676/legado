package io.legado.app.core.host.narcissusstep

/**
 * 水仙花茎分层统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 零值空态次数；degradedCount = 层高不足次数；readyCount = 分层合度次数；
 * reduceCount = 触发减花提示次数；flowerZeroCount = 花数为零次数；stemZeroCount = 茎高为零次数；
 * diameterZeroCount = 花径为零次数。
 */
data class NarcissusstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val reduceCount: Int = 0,
    val flowerZeroCount: Int = 0,
    val stemZeroCount: Int = 0,
    val diameterZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "reduceCount" to reduceCount,
        "flowerZeroCount" to flowerZeroCount,
        "stemZeroCount" to stemZeroCount,
        "diameterZeroCount" to diameterZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: NarcissusstepStats = NarcissusstepStats()
    }
}
