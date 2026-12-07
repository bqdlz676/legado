package io.legado.app.core.host.rubyseg

/** 注音切分统计只读快照（累计计数，不参与判定）。 */
data class RubysegStats(
    val eventTotal: Int = 0,
    val alignedUnits: Int = 0,
    val spreadUnits: Int = 0,
    val splitUnits: Int = 0,
    val rejectedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "alignedUnits" to alignedUnits,
        "spreadUnits" to spreadUnits,
        "splitUnits" to splitUnits,
        "rejectedCount" to rejectedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: RubysegStats = RubysegStats()
    }
}
