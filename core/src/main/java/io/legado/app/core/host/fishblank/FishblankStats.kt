package io.legado.app.core.host.fishblank

/**
 * 鱼纹压印·空态收口统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 三类空态次数；degradedCount = 身长过宽降级次数；readyCount = 齐备次数；
 * blankKindCount = 归类到空态的次数；overflowCount = 触发过宽提示次数。
 */
data class FishblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val blankKindCount: Int = 0,
    val overflowCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "blankKindCount" to blankKindCount,
        "overflowCount" to overflowCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FishblankStats = FishblankStats()
    }
}
