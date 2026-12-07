package io.legado.app.core.host.tocdepth2

/**
 * 层级归一化统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 无法处置被拒的事件次数；
 * repairedCount = 跳级修补（父级缺失补一级）的行数；abnormalCount = 原始层级越界
 * （小于 1 或大于 4）的行数；clampedCount = 越界值被夹到 1..4 的行数；
 * degradedCount = 本轮数据被降级（异常或修补）的事件次数。
 */
data class TocDepth2Stats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val repairedCount: Int = 0,
    val abnormalCount: Int = 0,
    val clampedCount: Int = 0,
    val degradedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "repairedCount" to repairedCount,
        "abnormalCount" to abnormalCount,
        "clampedCount" to clampedCount,
        "degradedCount" to degradedCount,
    )

    companion object {
        /** 空统计：全零。 */
        val Empty: TocDepth2Stats = TocDepth2Stats()
    }
}
