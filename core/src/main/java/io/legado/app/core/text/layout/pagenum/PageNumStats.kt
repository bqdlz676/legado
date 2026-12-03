package io.legado.app.core.text.layout.pagenum

/**
 * 页码编排统计快照：段数 / 总页数 / 四体例页数 / 七类标记次数 / 最长页码 / 重起段数。
 *
 * 〔口径〕计数只累加不回写编排裁决；空输入全零。快照只读，供版式复盘与页脚页码
 * 对账；标记口径与 [Segment] / [PageEntry] / [Sequence] 同系。
 *
 * @property segmentCount 入参段数。
 * @property totalPages 实际产出的页码条目数。
 * @property hanPages 汉字体例页数（回落之后的实际体例）。
 * @property arabicPages 阿拉伯体例页数。
 * @property romanUpperPages 大写罗马页数。
 * @property romanLowerPages 小写罗马页数。
 * @property invalidCount 非法条目次数（体例回落 + 渲染非法）。
 * @property assumedCount 体例名解析回落假设为汉字的条目次数。
 * @property romanOverflowCount 罗马超 3999 回落阿拉伯的条目次数。
 * @property overRangeCount 汉字超 9999 位阶上限的条目次数。
 * @property emptyCount 空段表留痕次数（0 / 1）。
 * @property clampedCount 起始页码 ≤0 被钳 1 的段数。
 * @property skippedCount 重叠卷号被跳过的段数。
 * @property maxLabelLength 最长页码文本字符数。
 * @property restartedSegmentCount 被重置（按卷重起）的段数。
 */
data class PageNumStats(
    val segmentCount: Int,
    val totalPages: Int,
    val hanPages: Int,
    val arabicPages: Int,
    val romanUpperPages: Int,
    val romanLowerPages: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val romanOverflowCount: Int,
    val overRangeCount: Int,
    val emptyCount: Int,
    val clampedCount: Int,
    val skippedCount: Int,
    val maxLabelLength: Int,
    val restartedSegmentCount: Int,
) {

    companion object {

        /** 空统计：全零，避免 0 被误读成「跑过一趟但无段」。 */
        val Empty: PageNumStats = PageNumStats(
            segmentCount = 0, totalPages = 0,
            hanPages = 0, arabicPages = 0, romanUpperPages = 0, romanLowerPages = 0,
            invalidCount = 0, assumedCount = 0, romanOverflowCount = 0, overRangeCount = 0,
            emptyCount = 0, clampedCount = 0, skippedCount = 0,
            maxLabelLength = 0, restartedSegmentCount = 0,
        )

        /**
         * 汇总一趟段表与编排结果。
         *
         * @param segments 入参段表。
         * @param sequence 编排结果。
         */
        fun summarize(segments: List<Segment>, sequence: Sequence): PageNumStats {
            if (segments.isEmpty() && sequence.empty) return Empty

            val entries = sequence.entries
            return PageNumStats(
                segmentCount = segments.size,
                totalPages = entries.size,
                hanPages = entries.count { it.style == Style.HAN },
                arabicPages = entries.count { it.style == Style.ARABIC },
                romanUpperPages = entries.count { it.style == Style.ROMAN_UPPER },
                romanLowerPages = entries.count { it.style == Style.ROMAN_LOWER },
                invalidCount = entries.count { it.invalid },
                assumedCount = entries.count { it.assumed },
                romanOverflowCount = entries.count { it.romanOverflow },
                overRangeCount = entries.count { it.overRange },
                emptyCount = if (sequence.empty) 1 else 0,
                clampedCount = sequence.clampedCount,
                skippedCount = sequence.skippedCount,
                maxLabelLength = entries.maxOfOrNull { it.label.length } ?: 0,
                restartedSegmentCount = sequence.restartedSegmentCount,
            )
        }
    }
}
