package io.legado.app.core.host.cutlabel

/**
 * 标签容字统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 档宽或字高为零的空态次数；truncatedCount = 标签被截断次数；
 * fitCount = 一次容下的次数；capacityTotal = 累计估算出的可容字数。
 */
data class CutlabelStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val truncatedCount: Int = 0,
    val fitCount: Int = 0,
    val capacityTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "truncatedCount" to truncatedCount,
        "fitCount" to fitCount,
        "capacityTotal" to capacityTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CutlabelStats = CutlabelStats()
    }
}
