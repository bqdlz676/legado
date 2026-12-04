package io.legado.app.core.text.layout.progress

/**
 * 纸带盘点：总行数、章数、最短 / 最长章行数、刻度数。
 *
 * 空书：总行数 0、章数 0、最短最长章行数记 0；[tickCount] 记请求刻度容量，
 * 退化后实际刻度条数见 [Ticks.size]，本件不替 UI 折算落字。
 *
 * @property totalLines 全书总行数。
 * @property chapterCount 章数。
 * @property shortestChapterLines 最短章行数；空书记 0。
 * @property longestChapterLines 最长章行数；空书记 0。
 * @property tickCount 请求刻度容量（非退化后实际条数）。
 */
data class ProgressStats(
    val totalLines: Int,
    val chapterCount: Int,
    val shortestChapterLines: Int,
    val longestChapterLines: Int,
    val tickCount: Int,
) {
    companion object {
        /** 从纸带单趟汇总；不复制行列，只取极值与计数。 */
        fun of(tape: BookTape, tickCount: Int): ProgressStats {
            val counts = tape.chapterLineCounts
            if (counts.isEmpty()) {
                return ProgressStats(
                    totalLines = 0,
                    chapterCount = 0,
                    shortestChapterLines = 0,
                    longestChapterLines = 0,
                    tickCount = tickCount,
                )
            }
            return ProgressStats(
                totalLines = tape.totalLines,
                chapterCount = counts.size,
                shortestChapterLines = counts.min(),
                longestChapterLines = counts.max(),
                tickCount = tickCount,
            )
        }
    }
}
