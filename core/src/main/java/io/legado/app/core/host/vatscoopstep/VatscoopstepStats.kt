package io.legado.app.core.host.vatscoopstep

/**
 * 捣浆分阶统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 负值次数；outOfRangeCount = 超量程次数；
 * readyCount = 落入在制阶次数；degradedCount = 烂浆过捣次数；
 * rawCount / coarseCount / mediumCount / fineCount / pulpedCount 分阶命中计数。
 */
data class VatscoopstepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val outOfRangeCount: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val rawCount: Int = 0,
    val coarseCount: Int = 0,
    val mediumCount: Int = 0,
    val fineCount: Int = 0,
    val pulpedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "outOfRangeCount" to outOfRangeCount,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "rawCount" to rawCount,
        "coarseCount" to coarseCount,
        "mediumCount" to mediumCount,
        "fineCount" to fineCount,
        "pulpedCount" to pulpedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: VatscoopstepStats = VatscoopstepStats()
    }
}
