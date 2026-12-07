package io.legado.app.core.host.audiobookmark

/**
 * 听书书签统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；rejectedCount = 删除目标不存在的次数；
 * invalidCount = 条目字段非法 / 阈值非法次数；duplicateCount = 同章同位去重条数；
 * mergedCount = 临近合并条数；survivorsCount = 当前存活书签数（每次刷新落位）。
 */
data class AudiobookmarkStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val duplicateCount: Int = 0,
    val mergedCount: Int = 0,
    val survivorsCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "duplicateCount" to duplicateCount,
        "mergedCount" to mergedCount,
        "survivorsCount" to survivorsCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: AudiobookmarkStats = AudiobookmarkStats()
    }
}
