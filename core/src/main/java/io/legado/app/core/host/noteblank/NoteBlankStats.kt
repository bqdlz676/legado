package io.legado.app.core.host.noteblank

/**
 * 空态装配统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每条事件；invalidCount = Failed 态下收到呈现 / 动作
 * 事件等非法支路次数；inconsistentCount = 成因与伴随标志不一致被记 Degraded 的次数；
 * actionCount = 登记清空筛选待执行动作的次数；rejectedCount / missingChapterCount
 * 本包无对应支路，恒为 0。
 */
data class NoteBlankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val inconsistentCount: Int = 0,
    val actionCount: Int = 0,
    val missingChapterCount: Int = 0,
) {

    /** 只读快照：键名稳定，供接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "inconsistentCount" to inconsistentCount,
        "actionCount" to actionCount,
        "missingChapterCount" to missingChapterCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: NoteBlankStats = NoteBlankStats()
    }
}
