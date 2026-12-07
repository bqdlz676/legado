package io.legado.app.core.host.pagesound

/**
 * 翻页音效累计统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = 宿主收到的每一次音效请求；readyCount / degradedCount / emptyCount /
 * failedCount 按四态分别计数；mutedCount = 静音请求次数；skippedCount = 判为跳音跳过次数；
 * sumVolume = 音量累加（Long 防溢出）；sumDurationMs = 时长累加（Long 防溢出）；
 * lastMs = 最近一次请求的入参时刻（不读系统钟）。
 */
data class PagesoundStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyCount: Int = 0,
    val failedCount: Int = 0,
    val mutedCount: Int = 0,
    val skippedCount: Int = 0,
    val sumVolume: Long = 0L,
    val sumDurationMs: Long = 0L,
    val lastMs: Long = 0L,
) {

    /** 平均音量：无样本时为 0，除法先判零，避免除零。 */
    fun avgVolume(): Int {
        if (eventTotal <= 0) return 0
        return (sumVolume / eventTotal.toLong()).toInt()
    }

    /** 平均时长毫秒：无样本时为 0，除法先判零，避免除零。 */
    fun avgDurationMs(): Int {
        if (eventTotal <= 0) return 0
        return (sumDurationMs / eventTotal.toLong()).toInt()
    }

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyCount" to emptyCount,
        "failedCount" to failedCount,
        "mutedCount" to mutedCount,
        "skippedCount" to skippedCount,
        "sumVolume" to sumVolume,
        "sumDurationMs" to sumDurationMs,
        "avgVolume" to avgVolume(),
        "avgDurationMs" to avgDurationMs(),
        "lastMs" to lastMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: PagesoundStats = PagesoundStats()
    }
}
