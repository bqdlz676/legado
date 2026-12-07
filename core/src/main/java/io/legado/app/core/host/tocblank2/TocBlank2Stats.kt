package io.legado.app.core.host.tocblank2

/**
 * 目录空态统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；emptyCount = 判为「目录为空」的次数；
 * collapsedCount = 判为「全折叠」的次数；illegalCount = 判为「层级非法」的次数；
 * failedCount = 判为「装载失败」的次数；degradedCount = 本轮数据被降级（层级非法）
 * 的事件次数。
 */
data class TocBlank2Stats(
    val eventTotal: Int = 0,
    val emptyCount: Int = 0,
    val collapsedCount: Int = 0,
    val illegalCount: Int = 0,
    val failedCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "emptyCount" to emptyCount,
        "collapsedCount" to collapsedCount,
        "illegalCount" to illegalCount,
        "failedCount" to failedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: TocBlank2Stats = TocBlank2Stats()
    }
}
