package io.legado.app.core.host.chapterrule

/**
 * 章节分隔线统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 无样式状态下被挡回的 SetLevel；
 * 钳制数 = level 越界钳到 [1,4] 或 weight 越界钳到 [0.5,3.0]；
 * 强制数 = level ≥3 虚线被强制打开；去重数 = 同 level 重复只留先到者；
 * 回落数 = 无匹配层级回落 level=1；成功数 = 被接受并改了状态的事件。
 * 本包无丢弃支路，对应字段不设。
 */
data class ChapterruleStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val forcedCount: Int = 0,
    val dedupedCount: Int = 0,
    val fallbackCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "forcedCount" to forcedCount,
        "dedupedCount" to dedupedCount,
        "fallbackCount" to fallbackCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ChapterruleStats = ChapterruleStats()
    }
}
