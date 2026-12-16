package io.legado.app.core.text.layout.scroll

/**
 * 连续纸带上的一行：全局序号、顶部 y、行高、章节归属。
 *
 * 坐标口径：[top] 相对纸带顶部（0 起），行底 [bottom] = top + height；
 * 行高由排版层量出注入，本件不做字号换算、不读字体度量。
 * 章节序号缺省 null 表示该行为跨章片段未标章，与分页层口径一致。
 *
 * @property ordinal 全局行序号，0 起，按阅读顺序递增。
 * @property top 行顶部 y（px，纸带坐标）。
 * @property height 行高（px），含已折进行内的行距 / 段前留白。
 * @property chapterIndex 所属章节序号；未标章为 null。
 */
data class ScrollLine(
    val ordinal: Int,
    val top: Int,
    val height: Int,
    val chapterIndex: Int? = null,
) {
    /** 行底 y（半开区间端点，不含行外间距）。 */
    val bottom: Int get() = top + height

    companion object {
        /**
         * 由逐行高度与章节归属拼纸带：序号 0 递增，[top] 逐行累加 height；空列返空表。
         * 章节表短于高度表时缺省行记 null；行距 / 段前留白已由排版层折进行高，此处不另加间距。
         */
        fun tape(heights: List<Int>, chapterIndexes: List<Int?> = emptyList()): List<ScrollLine> {
            var top = 0
            return heights.mapIndexed { idx, h ->
                val line = ScrollLine(
                    ordinal = idx,
                    top = top,
                    height = h,
                    chapterIndex = chapterIndexes.getOrNull(idx),
                )
                top += h
                line
            }
        }

        /** 纸带总高：末行底部 y；空纸带记 0，不造占位行。 */
        fun totalHeight(lines: List<ScrollLine>): Int = lines.lastOrNull()?.bottom ?: 0
    }
}
