package io.legado.app.core.host.hairtipstep

/**
 * 齐毫分阶累计统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 正常落阶次数；emptyCount = 笔头长为零次数；
 * degradedCount = 超长次数；failedCount = 非法入参次数；selectCount…mountCount = 落入各工序阶次数。
 */
data class HairtipstepStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val failedCount: Int = 0,
    val selectCount: Int = 0,
    val combCount: Int = 0,
    val alignCount: Int = 0,
    val tieCount: Int = 0,
    val mountCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "failedCount" to failedCount,
        "selectCount" to selectCount,
        "combCount" to combCount,
        "alignCount" to alignCount,
        "tieCount" to tieCount,
        "mountCount" to mountCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: HairtipstepStats = HairtipstepStats()
    }
}
