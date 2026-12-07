package io.legado.app.core.host.magnolstep

/**
 * 玉兰纹枝上布花统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 花数/枝长/花径为零次数；degradedCount = 过密次数；readyCount = 排布正常次数；
 * countZeroCount = 花数为零次数；lengthZeroCount = 枝长为零次数；diameterZeroCount = 花径为零次数；
 * denseCount = 触发过密提示次数。
 */
data class MagnolstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val countZeroCount: Int = 0,
    val lengthZeroCount: Int = 0,
    val diameterZeroCount: Int = 0,
    val denseCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "countZeroCount" to countZeroCount,
        "lengthZeroCount" to lengthZeroCount,
        "diameterZeroCount" to diameterZeroCount,
        "denseCount" to denseCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MagnolstepStats = MagnolstepStats()
    }
}
