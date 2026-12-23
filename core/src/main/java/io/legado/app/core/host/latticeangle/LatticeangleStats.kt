package io.legado.app.core.host.latticeangle

/**
 * 角度测算统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；measureCount = 已处理的测算条数；
 * flatCount = 判过扁落 Degraded 的次数；emptyCount = 边长为 0 落 Empty 的次数；
 * failedCount = 非法输入落 Failed 的次数。
 */
data class LatticeangleStats(
    val eventTotal: Int = 0,
    val measureCount: Int = 0,
    val flatCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "measureCount" to measureCount,
        "flatCount" to flatCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LatticeangleStats = LatticeangleStats()
    }
}
