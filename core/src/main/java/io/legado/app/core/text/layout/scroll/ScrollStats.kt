package io.legado.app.core.text.layout.scroll

/**
 * 纸带统计：总行数、纸带总高、平均行高、章节数。
 *
 * @property totalLines 总行数；空纸带 0。
 * @property totalHeight 纸带总高（末行底部 y）；空纸带 0。
 * @property averageLineHeight 平均行高 = 总高 / 行数；空纸带 0.0，不除零。
 * @property chapterCount 去重后的非空章节数；未标章行不计入。
 */
data class ScrollStats(
    val totalLines: Int,
    val totalHeight: Int,
    val averageLineHeight: Double,
    val chapterCount: Int,
) {
    companion object {
        /** 空纸带统计：全零，避免 0 被误读成「第 0 章有内容」。 */
        val Empty: ScrollStats = ScrollStats(0, 0, 0.0, 0)

        /** 单趟汇总；不复制行列表，只累加高度与去重章节。 */
        fun of(lines: List<ScrollLine>): ScrollStats {
            if (lines.isEmpty()) return Empty
            var height = 0
            val chapters = mutableSetOf<Int>()
            for (line in lines) {
                height += line.height
                line.chapterIndex?.let { chapters += it }
            }
            return ScrollStats(
                totalLines = lines.size,
                totalHeight = height,
                averageLineHeight = height.toDouble() / lines.size,
                chapterCount = chapters.size,
            )
        }
    }
}
