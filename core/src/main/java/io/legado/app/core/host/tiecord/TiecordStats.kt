package io.legado.app.core.host.tiecord

/**
 * 系绳兜底统计快照（只读累计，不参与兜底判定）。
 *
 * 口径：eventTotal = 收到的每一条兜底判定；recoveredCount = 钳回可用区间次数；
 * fallbackCount = 直接落默认囊形次数；emptyShapeCount/zeroPorosityCount/
 * negativeWeightCount/allNanCount/oversizeCount/undersizeCount = 六类缺陷各自命中次数。
 */
data class TiecordStats(
    val eventTotal: Int = 0,
    val recoveredCount: Int = 0,
    val fallbackCount: Int = 0,
    val emptyShapeCount: Int = 0,
    val zeroPorosityCount: Int = 0,
    val negativeWeightCount: Int = 0,
    val allNanCount: Int = 0,
    val oversizeCount: Int = 0,
    val undersizeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "recoveredCount" to recoveredCount,
        "fallbackCount" to fallbackCount,
        "emptyShapeCount" to emptyShapeCount,
        "zeroPorosityCount" to zeroPorosityCount,
        "negativeWeightCount" to negativeWeightCount,
        "allNanCount" to allNanCount,
        "oversizeCount" to oversizeCount,
        "undersizeCount" to undersizeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TiecordStats = TiecordStats()
    }
}
