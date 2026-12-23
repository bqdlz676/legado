package io.legado.app.core.host.explorestep

/**
 * D21 发现页手卷步进统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 入参非法次数；
 * emptyCount = 零宽占位次数；degradedCount = 三屏铺底次数；readyCount = 常规收口次数；
 * bottomCount = 触底次数；paddedCount = 内容不足铺底次数；
 * visibleZeroCount = 可视宽为零次数；contentZeroCount = 内容宽为零次数。
 */
data class ExplorestepStats(
    val eventTotal: Int = 0,
    val invalidCount: Int = 0,
    val emptyCount: Int = 0,
    val degradedCount: Int = 0,
    val readyCount: Int = 0,
    val bottomCount: Int = 0,
    val paddedCount: Int = 0,
    val visibleZeroCount: Int = 0,
    val contentZeroCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "invalidCount" to invalidCount,
        "emptyCount" to emptyCount,
        "degradedCount" to degradedCount,
        "readyCount" to readyCount,
        "bottomCount" to bottomCount,
        "paddedCount" to paddedCount,
        "visibleZeroCount" to visibleZeroCount,
        "contentZeroCount" to contentZeroCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ExplorestepStats = ExplorestepStats()
    }
}
