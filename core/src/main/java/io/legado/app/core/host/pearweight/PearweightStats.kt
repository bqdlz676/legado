package io.legado.app.core.host.pearweight

/**
 * 梨花纹压印压深计量统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 纸厚为零次数；degradedCount = 压穿次数；readyCount = 压深安全次数；
 * thickZeroCount = 纸厚为零次数；piercedCount = 触发压穿提示次数。
 */
data class PearweightStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val thickZeroCount: Int = 0,
    val piercedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "thickZeroCount" to thickZeroCount,
        "piercedCount" to piercedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PearweightStats = PearweightStats()
    }
}
