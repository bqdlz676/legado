package io.legado.app.core.host.readingquires

/**
 * 折帖统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；invalidCount = 容量非正、越界标注的次数；
 * overflowCount = 单段字数超过一帖容量、被独立成帖兜底的段落数；quireCount = 最近一趟
 * 切分出的帖数；droppedParagraphs = 空段之外被丢弃的段落数（本包无丢弃支路，恒 0）；
 * rejectedCount 本包无拒收支路，恒 0。
 */
data class ReadingquiresStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val overflowCount: Int = 0,
    val quireCount: Int = 0,
    val droppedParagraphs: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "overflowCount" to overflowCount,
        "quireCount" to quireCount,
        "droppedParagraphs" to droppedParagraphs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ReadingquiresStats = ReadingquiresStats()
    }
}
