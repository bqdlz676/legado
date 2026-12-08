package io.legado.app.core.host.bookplateframe

/**
 * 书票框统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的事件总数；rejectedCount = 非法画幅改内边距、非有限尺寸或非有限内边距拒入；
 * clampedCount = 长宽比越界被钳；extremeCount = 极端长宽比判否；
 * reclampedCount = 尺寸变化后内边距按新上限重钳。空序列记 Empty，不除零。
 */
data class BookplateframeStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val extremeCount: Int = 0,
    val reclampedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "extremeCount" to extremeCount,
        "reclampedCount" to reclampedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BookplateframeStats = BookplateframeStats()
    }
}
