package io.legado.app.core.host.tenonfitstep

/**
 * 榫合分阶统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 本阶合格；
 * missCount = 等级不足待返工；rejectCount = 超拒收界；invalidCount = 入参非法；
 * defectCountTotal = 选料瑕疵超标次数；g1/g2/g3/g4Count = 落各档次数，供看配合精度分布。
 */
data class TenonfitstepStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val missCount: Int = 0,
    val rejectCount: Int = 0,
    val invalidCount: Int = 0,
    val defectCountTotal: Int = 0,
    val g1Count: Int = 0,
    val g2Count: Int = 0,
    val g3Count: Int = 0,
    val g4Count: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "missCount" to missCount,
        "rejectCount" to rejectCount,
        "invalidCount" to invalidCount,
        "defectCountTotal" to defectCountTotal,
        "g1Count" to g1Count,
        "g2Count" to g2Count,
        "g3Count" to g3Count,
        "g4Count" to g4Count,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TenonfitstepStats = TenonfitstepStats()
    }
}
