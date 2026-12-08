package io.legado.app.core.host.pagefold2

/**
 * 折角累计统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = 宿主收到的每一次折角请求；readyCount / degradedCount / emptyCount /
 * failedCount 按四态分别计数；triggeredCount = 达到触发阈值的次数；
 * sumShadowWidth = 阴影带宽度累加（Long 防溢出）；maxProgress = 见过的最大夹紧后进度；
 * lastMs = 最近一次请求的入参时刻（不读系统钟）。
 */
data class Pagefold2Stats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val triggeredCount: Int = 0,
    val sumShadowWidth: Long = 0L,
    val maxProgress: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 平均阴影带宽度：无样本时为 0，除法先判零，避免除零。 */
    fun avgShadowWidth(): Int {
        if (eventTotal <= 0) return 0
        return (sumShadowWidth / eventTotal.toLong()).toInt()
    }

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "triggeredCount" to triggeredCount,
        "sumShadowWidth" to sumShadowWidth,
        "maxProgress" to maxProgress,
        "avgShadowWidth" to avgShadowWidth(),
        "lastMs" to lastMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Pagefold2Stats = Pagefold2Stats()
    }
}
