package io.legado.app.core.a2.offset2

/**
 * 章节偏移定位内核：字符偏移 ↔ 章节 ↔ 百分比三向互算，越界夹取，半开区间口径。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程。章节长度序列由上层排版引擎
 * 汇总，本层只在给定长度表上做定位与换算。
 *
 * 区间口径：第 i 章占全书半开区间 [cumStart, cumEnd)，章尾偏移不含；全书合法偏移
 * 为 0..total-1，偏移等于 total 视为贴尾越界，夹到末章末位。
 */
object OffsetLocator {

    /** 目录是否可参与定位：非空、长度非负、总字数大于 0。 */
    private fun validLayout(lengths: List<Int>): Boolean =
        lengths.isNotEmpty() && lengths.all { it >= 0 } && lengths.sum() > 0

    /** 全书总字数；目录非法时返 0。 */
    fun totalLength(lengths: List<Int>): Int = if (validLayout(lengths)) lengths.sum() else 0

    /**
     * 由全书字符偏移定位章节与章内偏移。
     *
     * @param globalOffset 全书偏移；负或 >= 总字数夹回端点并标 [Mark2.CLAMPED]
     */
    fun locate(globalOffset: Int, lengths: List<Int>): LocateResult {
        if (!validLayout(lengths)) return LocateResult(null, Mark2.INVALID)
        val total = lengths.sum()
        val wasOutOfBounds = globalOffset < 0 || globalOffset >= total
        val safe = globalOffset.coerceIn(0, total - 1)
        val point = locateByCumulative(safe, lengths)
        return LocateResult(point, if (wasOutOfBounds) Mark2.CLAMPED else Mark2.PLAIN)
    }

    /**
     * 由章节号 + 章内偏移反查全书定位点。
     *
     * @param chapterIndex 章节序号；越界判 [Mark2.INVALID]
     * @param offsetInChapter 章内偏移；负或 >= 本章长度夹回端点并标 [Mark2.CLAMPED]
     */
    fun locateChapter(chapterIndex: Int, offsetInChapter: Int, lengths: List<Int>): LocateResult {
        if (!validLayout(lengths)) return LocateResult(null, Mark2.INVALID)
        if (chapterIndex !in lengths.indices) return LocateResult(null, Mark2.INVALID)
        val chapterLength = lengths[chapterIndex]
        val wasOutOfBounds = offsetInChapter < 0 || offsetInChapter >= chapterLength
        val safeInChapter = offsetInChapter.coerceIn(0, chapterLength - 1)
        val global = cumulativeStart(chapterIndex, lengths) + safeInChapter
        val percent = percentOf(global, lengths.sum())
        val point = OffsetPoint(
            chapterIndex = chapterIndex,
            offsetInChapter = safeInChapter,
            globalOffset = global,
            percent = percent,
            mark = if (wasOutOfBounds) Mark2.CLAMPED else Mark2.PLAIN,
        )
        return LocateResult(point, point.mark)
    }

    /** 百分比换算全书偏移；总字数非正判 [Mark2.INVALID]。 */
    fun percentToOffset(percent: Double, totalChars: Int): OffsetConvertResult {
        if (totalChars <= 0) return OffsetConvertResult(0, Mark2.INVALID)
        val wasOutOfBounds = percent < 0.0 || percent > 100.0
        val safePercent = percent.coerceIn(0.0, 100.0)
        val offset = Math.round(safePercent / 100.0 * totalChars).toInt().coerceIn(0, totalChars)
        return OffsetConvertResult(offset, if (wasOutOfBounds) Mark2.CLAMPED else Mark2.PLAIN)
    }

    /** 全书偏移换算百分比；总字数非正返 0.0 并标 [Mark2.INVALID]；偏移越界夹回并标 [Mark2.CLAMPED]。 */
    fun offsetToPercent(globalOffset: Int, totalChars: Int): PercentResult {
        if (totalChars <= 0) return PercentResult(0.0, Mark2.INVALID)
        val wasOutOfBounds = globalOffset < 0 || globalOffset > totalChars
        val safe = globalOffset.coerceIn(0, totalChars)
        val mark = if (wasOutOfBounds) Mark2.CLAMPED else Mark2.PLAIN
        return PercentResult(percentOf(safe, totalChars), mark)
    }

    /** 取章节半开区间；章节号越界返 null。 */
    fun chapterBounds(index: Int, lengths: List<Int>): ChapterSegment? {
        if (!validLayout(lengths) || index !in lengths.indices) return null
        val start = cumulativeStart(index, lengths)
        val end = start + lengths[index]
        return ChapterSegment(index = index, startOffset = start, endOffset = end, length = lengths[index])
    }

    /** 定位到具体章节：累计偏移落在哪一章。 */
    private fun locateByCumulative(globalOffset: Int, lengths: List<Int>): OffsetPoint {
        var cursor = 0
        lengths.forEachIndexed { index, length ->
            val end = cursor + length
            if (globalOffset < end) {
                return OffsetPoint(
                    chapterIndex = index,
                    offsetInChapter = globalOffset - cursor,
                    globalOffset = globalOffset,
                    percent = percentOf(globalOffset, lengths.sum()),
                    mark = Mark2.PLAIN,
                )
            }
            cursor = end
        }
        // 理论不可达：safe 已夹到 total-1，兜底落末章。
        val last = lengths.lastIndex
        return OffsetPoint(last, lengths[last] - 1, globalOffset, percentOf(globalOffset, lengths.sum()), Mark2.PLAIN)
    }

    private fun cumulativeStart(index: Int, lengths: List<Int>): Int =
        lengths.subList(0, index).sum()

    private fun percentOf(offset: Int, total: Int): Double =
        Math.round(offset.toDouble() / total * 10000.0) / 100.0
}
