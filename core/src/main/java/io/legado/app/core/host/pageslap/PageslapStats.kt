package io.legado.app.core.host.pageslap

/**
 * 连翻拍击累计统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = 宿主收到的每一次拍击请求；readyCount / degradedCount / emptyCount /
 * failedCount 按四态分别计数；mergedCount = 并入同一次翻页的次数；throttledCount = 节流
 * 仍有剩余时间的次数；sumIntervalMs = 间隔累加（Long 防溢出）；lastMs = 最近一次请求的
 * 入参时刻（不读系统钟）。
 */
data class PageslapStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val mergedCount: Int = 0,
    val throttledCount: Int = 0,
    val sumIntervalMs: Long = 0L,
    val lastMs: Long = 0L,
) {

    /** 平均间隔毫秒：无样本时为 0，除法先判零，避免除零。 */
    fun avgIntervalMs(): Long {
        if (eventTotal <= 0) return 0L
        return sumIntervalMs / eventTotal.toLong()
    }

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "mergedCount" to mergedCount,
        "throttledCount" to throttledCount,
        "sumIntervalMs" to sumIntervalMs,
        "avgIntervalMs" to avgIntervalMs(),
        "lastMs" to lastMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PageslapStats = PageslapStats()
    }
}
