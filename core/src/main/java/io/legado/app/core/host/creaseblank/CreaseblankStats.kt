package io.legado.app.core.host.creaseblank

/**
 * 折痕空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * blankCount = 命中空态次数；degradedCount = 自相矛盾装配次数；readyCount = 有效折痕次数。
 */
data class CreaseblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val blankCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "blankCount" to blankCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: CreaseblankStats = CreaseblankStats()
    }
}
