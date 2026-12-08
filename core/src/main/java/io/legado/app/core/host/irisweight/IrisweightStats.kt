package io.legado.app.core.host.irisweight

/**
 * 鸢尾纹花色加权统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；emptyCount = 空样本次数；
 * readyCount = 正常出排序次数；vibrancyCount = 艳色方案次数；softnessCount = 柔色方案次数。
 */
data class IrisweightStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val vibrancyCount: Int = 0,
    val softnessCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "vibrancyCount" to vibrancyCount,
        "softnessCount" to softnessCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: IrisweightStats = IrisweightStats()
    }
}
