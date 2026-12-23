package io.legado.app.core.host.layoutcell

/**
 * 栅格落位统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rowCount = 完成落位的行数；
 * overflowCount = 越出版心宽的行数；blankWidthCount = 起止相同的空宽行数；
 * invalidCount = 参数非法次数。
 */
data class LayoutcellStats(
    val eventTotal: Int = 0,
    val rowCount: Int = 0,
    val overflowCount: Int = 0,
    val blankWidthCount: Int = 0,
    val invalidCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rowCount" to rowCount,
        "overflowCount" to overflowCount,
        "blankWidthCount" to blankWidthCount,
        "invalidCount" to invalidCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LayoutcellStats = LayoutcellStats()
    }
}
