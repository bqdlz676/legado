package io.legado.app.core.host.footnotepopup

/**
 * 脚注弹窗统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的全部事件；拒数 = 打开不存在的 id；钳制数 = 锚点越界被限位；
 * 命中数 = 再次打开同 id 直接命中缓存；覆盖数 = 同 id 重复 DataReady 后写覆盖；
 * 空注数 = 打开了正文为空的脚注。空序列记 [Empty]，不除零。
 */
data class FootnotePopupStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val hitCount: Int = 0,
    val overwriteCount: Int = 0,
    val emptyNoteCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "hitCount" to hitCount,
        "overwriteCount" to overwriteCount,
        "emptyNoteCount" to emptyNoteCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: FootnotePopupStats = FootnotePopupStats()
    }
}
