package io.legado.app.core.host.batstep

/**
 * 蝠列排布统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 蝠数/间距/框宽为零的空态次数；overflowCount = 累计超宽次数；
 * batTotal = 累计参与排布的蝠数；widthTotal = 累计总占宽。
 */
data class BatstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val overflowCount: Int = 0,
    val batTotal: Int = 0,
    val widthTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "overflowCount" to overflowCount,
        "batTotal" to batTotal,
        "widthTotal" to widthTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BatstepStats = BatstepStats()
    }
}
