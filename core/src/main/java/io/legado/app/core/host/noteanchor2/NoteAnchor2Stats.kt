package io.legado.app.core.host.noteanchor2

/**
 * 锚点校验统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每条事件；invalidCount = 正文长度为负等非法支路次数；
 * correctedCount = 起止倒置被交换纠正的次数；clampedCount = 越界偏移被钳回合法区间的
 * 次数；rejectedCount / missingChapterCount 本包无对应支路，恒为 0。
 */
data class NoteAnchor2Stats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val correctedCount: Int = 0,
    val clampedCount: Int = 0,
    val missingChapterCount: Int = 0,
) {

    /** 只读快照：键名稳定，供接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "correctedCount" to correctedCount,
        "clampedCount" to clampedCount,
        "missingChapterCount" to missingChapterCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: NoteAnchor2Stats = NoteAnchor2Stats()
    }
}
