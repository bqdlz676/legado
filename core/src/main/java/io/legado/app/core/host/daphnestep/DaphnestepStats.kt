package io.legado.app.core.host.daphnestep

/**
 * 瑞香纹花序间距统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 花序数/本宽/花径为零次数；degradedCount = 需减序次数；readyCount = 排布正常次数；
 * countZeroCount = 花序数为零次数；widthZeroCount = 本宽为零次数；reduceCount = 触发减序提示次数。
 */
data class DaphnestepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val countZeroCount: Int = 0,
    val widthZeroCount: Int = 0,
    val reduceCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "countZeroCount" to countZeroCount,
        "widthZeroCount" to widthZeroCount,
        "reduceCount" to reduceCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DaphnestepStats = DaphnestepStats()
    }
}
