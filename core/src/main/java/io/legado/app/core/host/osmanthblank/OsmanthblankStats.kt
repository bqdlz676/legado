package io.legado.app.core.host.osmanthblank

/**
 * 桂花纹空态归因统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 命中空态次数；readyCount = 三参齐备次数；
 * clusterZeroCount = 簇数为零次数；grainInvalidCount = 粒径非法次数；branchZeroCount = 枝数为零次数。
 */
data class OsmanthblankStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val readyCount: Int = 0,
    val clusterZeroCount: Int = 0,
    val grainInvalidCount: Int = 0,
    val branchZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "readyCount" to readyCount,
        "clusterZeroCount" to clusterZeroCount,
        "grainInvalidCount" to grainInvalidCount,
        "branchZeroCount" to branchZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: OsmanthblankStats = OsmanthblankStats()
    }
}
