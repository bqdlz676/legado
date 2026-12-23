package io.legado.app.core.host.peachform

/**
 * 桃纹压印果形配比统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 果宽/果高为零次数；degradedCount = 过扁次数；readyCount = 配比正常次数；
 * widthZeroCount = 果宽为零次数；heightZeroCount = 果高为零次数；flatCount = 触发过扁提示次数。
 */
data class PeachformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val widthZeroCount: Int = 0,
    val heightZeroCount: Int = 0,
    val flatCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "widthZeroCount" to widthZeroCount,
        "heightZeroCount" to heightZeroCount,
        "flatCount" to flatCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PeachformStats = PeachformStats()
    }
}
