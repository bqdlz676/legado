package io.legado.app.core.host.petalblank

/**
 * 花边空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；lengthZeroCount = 总长为零次数；
 * pitchInvalidCount = 花距为零次数；petalZeroCount = 花瓣为零次数。
 */
data class PetalblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val lengthZeroCount: Int = 0,
    val pitchInvalidCount: Int = 0,
    val petalZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "lengthZeroCount" to lengthZeroCount,
        "pitchInvalidCount" to pitchInvalidCount,
        "petalZeroCount" to petalZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PetalblankStats = PetalblankStats()
    }
}
