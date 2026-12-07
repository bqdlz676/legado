package io.legado.app.core.host.exploreform

/**
 * D21 发现页手卷槽位排布统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 零值占位次数；degradedCount = 需补位次数；readyCount = 排满次数；
 * countZeroCount = 卡数为零次数；widthZeroCount = 卡宽为零次数；
 * visibleZeroCount = 可视宽为零次数；fillerCount = 触发骨架补位次数。
 */
data class ExploreformStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val countZeroCount: Int = 0,
    val widthZeroCount: Int = 0,
    val visibleZeroCount: Int = 0,
    val fillerCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "countZeroCount" to countZeroCount,
        "widthZeroCount" to widthZeroCount,
        "visibleZeroCount" to visibleZeroCount,
        "fillerCount" to fillerCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExploreformStats = ExploreformStats()
    }
}
