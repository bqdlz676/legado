package io.legado.app.core.host.fillfragrance

/**
 * 装香分阶统计快照（只读累计，不参与落阶判定）。
 *
 * 口径：eventTotal = 收到的每一条分阶判定；cutCount/sewCount/fillCount/sealCount/tieCount
 * = 分别落入五道工序的次数；invalidCount = 非法孔隙率次数；boundaryCount = 恰落边界值次数；
 * validCount = 落阶成功次数；minutesTotal = 成功条目当量工时合计。
 * 分道工时：minutesCut…minutesTie 按工序单列工时合计，便于看哪一道最占工时。
 */
data class FillfragranceStats(
    val eventTotal: Int = 0,
    val cutCount: Int = 0,
    val sewCount: Int = 0,
    val fillCount: Int = 0,
    val sealCount: Int = 0,
    val tieCount: Int = 0,
    val invalidCount: Int = 0,
    val boundaryCount: Int = 0,
    val validCount: Int = 0,
    val minutesTotal: Int = 0,
    val minutesCut: Int = 0,
    val minutesSew: Int = 0,
    val minutesFill: Int = 0,
    val minutesSeal: Int = 0,
    val minutesTie: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "cutCount" to cutCount,
        "sewCount" to sewCount,
        "fillCount" to fillCount,
        "sealCount" to sealCount,
        "tieCount" to tieCount,
        "invalidCount" to invalidCount,
        "boundaryCount" to boundaryCount,
        "validCount" to validCount,
        "minutesTotal" to minutesTotal,
        "minutesCut" to minutesCut,
        "minutesSew" to minutesSew,
        "minutesFill" to minutesFill,
        "minutesSeal" to minutesSeal,
        "minutesTie" to minutesTie,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FillfragranceStats = FillfragranceStats()
    }
}
