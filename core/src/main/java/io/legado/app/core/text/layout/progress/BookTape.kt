package io.legado.app.core.text.layout.progress

/**
 * 全书纸带：按章录入排版后的行数，累加出全局行序号区间 [startLine, endLine) 与总行数。
 *
 * 〔半开口径〕第 c 章占 `[prefix[c], prefix[c+1])`：章首行归属本章，章末行的下一行归下一章；
 * 空章（0 行）区间退化为同一点，不占行。空书（章表为空）[totalLines] = 0，所有查询兜底不抛。
 *
 * 〔为什么记行序号而不是字符偏移〕行高随字号 / 版式变化，纸带只记排版后行数；字符偏移归正文层，
 * 本件不读文本、不读平台状态，纯 JVM 可测。
 *
 * @property chapterLineCounts 各章排版行数；负值按 0 兜底，脏输入不传染累加。
 */
class BookTape private constructor(
    val chapterLineCounts: List<Int>,
    private val prefix: IntArray,
) {
    /** 总行数；空书 0。prefix 长度恒为章数 + 1，末元素即累加总和。 */
    val totalLines: Int get() = prefix[prefix.size - 1]

    /** 章数；空书 0。 */
    val chapterCount: Int get() = chapterLineCounts.size

    /** 第 [chapterIndex] 章首行全局序号；越界返 0（空拓扑兜底，不抛）。 */
    fun startLine(chapterIndex: Int): Int {
        if (chapterIndex < 0 || chapterIndex >= chapterCount) return 0
        return prefix[chapterIndex]
    }

    /** 第 [chapterIndex] 章末行后的全局序号（半开右端）；越界返 [totalLines]。 */
    fun endLine(chapterIndex: Int): Int {
        if (chapterIndex < 0 || chapterIndex >= chapterCount) return totalLines
        return prefix[chapterIndex + 1]
    }

    /** 章区间 [start, end)；越界章返 null，调用方自行兜底。 */
    fun interval(chapterIndex: Int): ChapterSpan? {
        if (chapterIndex < 0 || chapterIndex >= chapterCount) return null
        return ChapterSpan(chapterIndex, prefix[chapterIndex], prefix[chapterIndex + 1])
    }

    /** 半开章区间：[start] 含、[end] 不含。 */
    data class ChapterSpan(val chapterIndex: Int, val start: Int, val end: Int) {
        /** 本章行数 = 右端 − 左端；空章为 0。 */
        val lineCount: Int get() = end - start
    }

    companion object {
        /** 由各章行数构建纸带；入参复制留存，外部后续改动不影响本件。 */
        fun of(chapterLineCounts: List<Int>): BookTape {
            val counts = chapterLineCounts.map { it.coerceAtLeast(0) }
            val prefix = IntArray(counts.size + 1)
            var acc = 0
            counts.forEachIndexed { index, lines ->
                acc += lines
                prefix[index + 1] = acc
            }
            return BookTape(counts, prefix)
        }
    }
}
