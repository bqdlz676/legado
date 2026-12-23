package io.legado.app.core.host.wisterstep

/**
 * 串列间距统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 串数为零或本宽为零次数；reduceCount = 累计判需减串次数；
 * clusterTotal = 累计参与排布的串数；widthTotal = 累计本宽像素；spacingTotal = 累计间距商。
 */
data class WisterstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val reduceCount: Int = 0,
    val clusterTotal: Int = 0,
    val widthTotal: Int = 0,
    val spacingTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "reduceCount" to reduceCount,
        "clusterTotal" to clusterTotal,
        "widthTotal" to widthTotal,
        "spacingTotal" to spacingTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: WisterstepStats = WisterstepStats()
    }
}
