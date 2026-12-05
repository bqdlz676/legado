package io.legado.app.core.host.shelfrowlabel

/**
 * 书架行标统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；droppedCount = 负行号丢弃；dedupedCount = 同行
 * 重复保留先到者；filledCount = 空白文本兜底；forcedOpenCount = 首行强制展开；
 * clampedCount = 可见行数越界被钳；rejectedCount = Toggle 到不存在的行被拒。
 * 空序列记 Empty，不除零。
 */
data class ShelfRowLabelStats(
    val eventTotal: Int = 0,
    val droppedCount: Int = 0,
    val dedupedCount: Int = 0,
    val filledCount: Int = 0,
    val forcedOpenCount: Int = 0,
    val clampedCount: Int = 0,
    val rejectedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "droppedCount" to droppedCount,
        "dedupedCount" to dedupedCount,
        "filledCount" to filledCount,
        "forcedOpenCount" to forcedOpenCount,
        "clampedCount" to clampedCount,
        "rejectedCount" to rejectedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ShelfRowLabelStats = ShelfRowLabelStats()
    }
}
