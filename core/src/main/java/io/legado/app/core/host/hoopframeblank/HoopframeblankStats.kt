package io.legado.app.core.host.hoopframeblank

/**
 * 兜底统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；normalCount = 未触发兜底次数；
 * recoveredCount = 触发兜底并夹紧到安全值次数；六个 case 计数与
 * [BlankReason] 一一对应，观测侧按类别名取名。
 */
data class HoopframeblankStats(
    val eventTotal: Int = 0,
    val normalCount: Int = 0,
    val recoveredCount: Int = 0,
    val emptyGroundCount: Int = 0,
    val zeroSpacingCount: Int = 0,
    val negativeThreadCount: Int = 0,
    val allNanCount: Int = 0,
    val extremeLargeCount: Int = 0,
    val extremeSmallCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "normalCount" to normalCount,
        "recoveredCount" to recoveredCount,
        "emptyGroundCount" to emptyGroundCount,
        "zeroSpacingCount" to zeroSpacingCount,
        "negativeThreadCount" to negativeThreadCount,
        "allNanCount" to allNanCount,
        "extremeLargeCount" to extremeLargeCount,
        "extremeSmallCount" to extremeSmallCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HoopframeblankStats = HoopframeblankStats()
    }
}
