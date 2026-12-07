package io.legado.app.core.host.magnolweight

/**
 * 玉兰纹压深纸厚统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 压深/纸厚为零次数；degradedCount = 压穿次数；readyCount = 压深安全次数；
 * depthZeroCount = 压深为零次数；paperZeroCount = 纸厚为零次数；punctureCount = 触发压穿提示次数。
 */
data class MagnolweightStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val depthZeroCount: Int = 0,
    val paperZeroCount: Int = 0,
    val punctureCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "depthZeroCount" to depthZeroCount,
        "paperZeroCount" to paperZeroCount,
        "punctureCount" to punctureCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: MagnolweightStats = MagnolweightStats()
    }
}
