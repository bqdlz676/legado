package io.legado.app.core.host.bambblank

/**
 * 竹节纹空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；heightZeroCount = 总高为零次数；
 * pitchInvalidCount = 节距为零次数；diameterZeroCount = 节径为零次数。
 */
data class BambblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val heightZeroCount: Int = 0,
    val pitchInvalidCount: Int = 0,
    val diameterZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "heightZeroCount" to heightZeroCount,
        "pitchInvalidCount" to pitchInvalidCount,
        "diameterZeroCount" to diameterZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BambblankStats = BambblankStats()
    }
}
