package io.legado.app.core.host.latticeblank

/**
 * 空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；checkCount = 已处理的检查条数；
 * blankCount = 单项空态落 Empty 的次数；compoundCount = 多项并存落 Degraded 的次数；
 * readyCount = 无空态落 Ready 的次数；failedCount = 装载失败落 Failed 的次数。
 */
data class LatticeblankStats(
    val eventTotal: Int = 0,
    val checkCount: Int = 0,
    val blankCount: Int = 0,
    val compoundCount: Int = 0,
    val readyCount: Int = 0,
    val failedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "checkCount" to checkCount,
        "blankCount" to blankCount,
        "compoundCount" to compoundCount,
        "readyCount" to readyCount,
        "failedCount" to failedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LatticeblankStats = LatticeblankStats()
    }
}
