package io.legado.app.core.host.cpcaxis

/**
 * 时间轴统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 年份倒置 / 宽非法 / 条数为负
 * 被记非法的次数；emptyCount = 零事件落 Empty 的次数；foldedCount = 触发折叠的排布次数；
 * clampedCount = 槽位坐标被夹紧出界的次数；slotTotal = 累计排布过的槽位条数；
 * tickTotal = 累计采用的刻度条数。
 */
data class CpcaxisStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val foldedCount: Int = 0,
    val clampedCount: Int = 0,
    val slotTotal: Int = 0,
    val tickTotal: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "foldedCount" to foldedCount,
        "clampedCount" to clampedCount,
        "slotTotal" to slotTotal,
        "tickTotal" to tickTotal,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CpcaxisStats = CpcaxisStats()
    }
}
