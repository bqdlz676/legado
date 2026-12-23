package io.legado.app.core.reading.state.select

/** 扩选档位：句子 / 段落两档。 */
enum class ExpandLevel {
    /** 向两侧扩到相邻句子断点。 */
    SENTENCE,

    /** 向两侧扩到所在段落断点。 */
    PARAGRAPH
}

/**
 * 扩选：按句子 / 段落两档向两侧外扩，边界夹在章内。
 *
 * 〔口径〕
 * - sentenceBreaks / paragraphBreaks 为已排序断点偏移（含 0、章长）；空表不扩边，原值钳章界。
 * - 起点回退到不大于起点的最近断点；终点进到不小于终点的最近断点。
 * - 非法入参（章节为负 / 区间非法 / 章长为负）回落 [TextRange.invalid]，不抛异常。
 */
object SelectExpand {

    fun expand(
        range: TextRange,
        level: ExpandLevel,
        chapterLength: Int,
        sentenceBreaks: List<Int>,
        paragraphBreaks: List<Int>,
    ): TextRange {
        if (!range.isValid || chapterLength < 0) return TextRange.invalid()
        val breaks = when (level) {
            ExpandLevel.SENTENCE -> sentenceBreaks
            ExpandLevel.PARAGRAPH -> paragraphBreaks
        }
        val lo = backTo(range.start, breaks, chapterLength)
        val hi = forwardTo(range.end, breaks, chapterLength)
        return TextRange.of(range.chapterIndex, lo, hi)
    }

    /** 回退到不大于 pos 的最近断点；无则章首 0。 */
    private fun backTo(pos: Int, breaks: List<Int>, length: Int): Int {
        if (breaks.isEmpty()) return pos.coerceIn(0, length)
        var best = 0
        for (b in breaks) {
            if (b <= pos) best = b else break
        }
        return best.coerceIn(0, length)
    }

    /** 进到不小于 pos 的最近断点；无则章末 length。 */
    private fun forwardTo(pos: Int, breaks: List<Int>, length: Int): Int {
        if (breaks.isEmpty()) return pos.coerceIn(0, length)
        var best = length
        for (b in breaks) {
            if (b >= pos) {
                best = b
                break
            }
        }
        return best.coerceIn(0, length)
    }
}
