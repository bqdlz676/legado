package io.legado.app.core.host.syrupcook

/**
 * 糖煮分阶统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；classifiedCount = 成功落阶次数；
 * invalidCount = 入参非法次数；nanCount = 非有限值次数；boundaryCount = 恰好压边界次数；
 * selectCount / peelCount / macerateCount / boilCount / dryCount = 落入各阶次数。
 */
data class SyrupCookStats(
    val eventTotal: Int = 0,
    val classifiedCount: Int = 0,
    val invalidCount: Int = 0,
    val nanCount: Int = 0,
    val boundaryCount: Int = 0,
    val selectCount: Int = 0,
    val peelCount: Int = 0,
    val macerateCount: Int = 0,
    val boilCount: Int = 0,
    val dryCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "classifiedCount" to classifiedCount,
        "invalidCount" to invalidCount,
        "nanCount" to nanCount,
        "boundaryCount" to boundaryCount,
        "selectCount" to selectCount,
        "peelCount" to peelCount,
        "macerateCount" to macerateCount,
        "boilCount" to boilCount,
        "dryCount" to dryCount,
    )

    /** 落入各阶次数合计，便于核对 classifiedCount 与分阶计数一致。 */
    fun stageTotal(): Int = selectCount + peelCount + macerateCount + boilCount + dryCount

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SyrupCookStats = SyrupCookStats()
    }
}
