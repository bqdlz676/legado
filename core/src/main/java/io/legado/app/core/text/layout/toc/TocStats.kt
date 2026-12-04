package io.legado.app.core.text.layout.toc

/**
 * 目录统计：各级条目数、折行条目数、点数不足条目数、跨页拆分次数。
 * 纯计数器汇总，不复制行内容；供自检与上层看板对账。
 *
 * @property entryCount 条目总数。
 * @property levelCounts 各级条目数，键为归一化级别 1..3。
 * @property wrappedEntryCount 折行成多行的条目数。
 * @property lowDotEntryCount 引导点退化为空格（余量不足）的条目数。
 * @property entrySplitCount 超页高被迫跨页拆分的条目数。
 */
data class TocStats(
    val entryCount: Int,
    val levelCounts: Map<Int, Int>,
    val wrappedEntryCount: Int,
    val lowDotEntryCount: Int,
    val entrySplitCount: Int,
) {
    companion object {
        /** 空统计：全零、空映射，避免 0 被误读成「第 0 条有内容」。 */
        val Empty: TocStats = TocStats(0, emptyMap(), 0, 0, 0)

        /** 由排版结果汇总；跨页标记由分页器回写在排版条目上。 */
        fun of(layout: TocLayoutResult): TocStats {
            val levelCounts = mutableMapOf<Int, Int>()
            var wrapped = 0
            var lowDot = 0
            for (entry in layout.entries) {
                levelCounts[entry.level] = (levelCounts[entry.level] ?: 0) + 1
                if (entry.lines.size > 1) wrapped += 1
                if (entry.noDots) lowDot += 1
            }
            return TocStats(
                entryCount = layout.entries.size,
                levelCounts = levelCounts,
                wrappedEntryCount = wrapped,
                lowDotEntryCount = lowDot,
                entrySplitCount = layout.entries.count { it.entrySplit },
            )
        }

        /** 由分页结果汇总；拆分次数以分页器回写的标记为准。 */
        fun ofPager(result: TocPagerResult): TocStats = of(result.layout)
    }
}
