package io.legado.app.core.host.jarkeep

/**
 * 六种兜底统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；normalCount = 入参正常次数；
 * guardedCount = 命中兜底次数；invalidCount = 非法组合次数；
 * 各 case 计数与 [BlankCase] 一一对应：emptyFruit / zeroMoisture / negDiameter /
 * allNan / oversize / undersize。
 */
data class JarKeepStats(
    val eventTotal: Int = 0,
    val normalCount: Int = 0,
    val guardedCount: Int = 0,
    val invalidCount: Int = 0,
    val emptyFruitCount: Int = 0,
    val zeroMoistureCount: Int = 0,
    val negDiameterCount: Int = 0,
    val allNanCount: Int = 0,
    val oversizeCount: Int = 0,
    val undersizeCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "normalCount" to normalCount,
        "guardedCount" to guardedCount,
        "invalidCount" to invalidCount,
        "emptyFruitCount" to emptyFruitCount,
        "zeroMoistureCount" to zeroMoistureCount,
        "negDiameterCount" to negDiameterCount,
        "allNanCount" to allNanCount,
        "oversizeCount" to oversizeCount,
        "undersizeCount" to undersizeCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: JarKeepStats = JarKeepStats()
    }
}
