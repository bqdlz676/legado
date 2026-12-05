package io.legado.app.core.a2.snippetx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * snippetx2 三件（SnippetX2 / MarkEscape2 / SnippetXStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：区间标记插入；重叠 / 相接区间合并；越界夹取记 CLAMPED；
 * 正文侧标记字面量转义；空文本 / 全区间夹空记 INVALID；统计分项对账。
 */
class SnippetX2Test {

    // ---- 正例 ----

    /** 正常：单区间包夹，普通段 ab、高亮段 cd、普通段 ef，PLAIN。 */
    @Test
    fun singleRangeMarked() {
        val r = SnippetX2.mark("abcdef", listOf(XRange2(2, 4, MarkX2.PLAIN)))
        assertEquals("ab<m>cd</m>ef", r.marked)
        assertEquals(3, r.segments.size)
        assertEquals("ab", r.segments[0].text)
        assertFalse(r.segments[0].highlighted)
        assertEquals("cd", r.segments[1].text)
        assertTrue(r.segments[1].highlighted)
        assertEquals(1, r.rangeCount)
        assertEquals(0, r.escapedCount)
        assertEquals(MarkX2.PLAIN, r.mark)
    }

    /** 正常：两个区间各自包夹，中间普通段 cd 保留。 */
    @Test
    fun twoRangesMarked() {
        val r = SnippetX2.mark(
            "abcdef",
            listOf(XRange2(0, 2, MarkX2.PLAIN), XRange2(4, 6, MarkX2.PLAIN)),
        )
        assertEquals("<m>ab</m>cd<m>ef</m>", r.marked)
        assertEquals(3, r.segments.size)
        assertEquals(2, r.rangeCount)
    }

    /** 正常：端点相接两区间合并为一对标签。 */
    @Test
    fun adjacentRangesMerged() {
        val r = SnippetX2.mark(
            "abcdef",
            listOf(XRange2(0, 2, MarkX2.PLAIN), XRange2(2, 4, MarkX2.PLAIN)),
        )
        assertEquals("<m>abcd</m>ef", r.marked)
        assertEquals(1, r.rangeCount)
    }

    /** 正常：重叠两区间合并，高亮段覆盖并集 bcdef。 */
    @Test
    fun overlappingRangesMerged() {
        val r = SnippetX2.mark(
            "abcdef",
            listOf(XRange2(1, 4, MarkX2.PLAIN), XRange2(3, 6, MarkX2.PLAIN)),
        )
        assertEquals("a<m>bcdef</m>", r.marked)
        assertEquals(1, r.rangeCount)
    }

    /** 正常：正文侧出现开签字面量，转义后不被读成标签，转义处记 1。 */
    @Test
    fun escapeOpenLiteralInPlain() {
        val r = SnippetX2.mark("ab<m>cd", listOf(XRange2(5, 7, MarkX2.PLAIN)))
        assertEquals("ab\\<m><m>cd</m>", r.marked)
        assertEquals(1, r.escapedCount)
        assertEquals(MarkX2.PLAIN, r.mark)
    }

    /** 正常：正文侧出现闭签字面量，转义后不被读成闭合标签。 */
    @Test
    fun escapeCloseLiteralInPlain() {
        val r = SnippetX2.mark("ab</m>cd", listOf(XRange2(0, 2, MarkX2.PLAIN)))
        assertEquals("<m>ab</m>\\</m>cd", r.marked)
        assertEquals(1, r.escapedCount)
    }

    /** 正常：整串高亮，成品为一对标签包住全文。 */
    @Test
    fun wholeTextHighlighted() {
        val r = SnippetX2.mark("abcdef", listOf(XRange2(0, 6, MarkX2.PLAIN)))
        assertEquals("<m>abcdef</m>", r.marked)
        assertEquals(1, r.segments.size)
        assertTrue(r.segments[0].highlighted)
    }

    // ---- 边界 / 钳制 ----

    /** 钳制：起点为负夹回串首，区间 [0,2)，记 CLAMPED。 */
    @Test
    fun outOfRangeStartClamped() {
        val r = SnippetX2.mark("abcdef", listOf(XRange2(-2, 2, MarkX2.PLAIN)))
        assertEquals("<m>ab</m>cdef", r.marked)
        assertEquals(MarkX2.CLAMPED, r.mark)
    }

    /** 钳制：终点超长夹回串尾，区间 [4,6)，记 CLAMPED。 */
    @Test
    fun outOfRangeEndClamped() {
        val r = SnippetX2.mark("abcdef", listOf(XRange2(4, 10, MarkX2.PLAIN)))
        assertEquals("abcd<m>ef</m>", r.marked)
        assertEquals(MarkX2.CLAMPED, r.mark)
    }

    /** 边界：两区间之间留普通段 c，不被合并吞掉。 */
    @Test
    fun gapBetweenRangesKept() {
        val r = SnippetX2.mark(
            "abcdef",
            listOf(XRange2(0, 2, MarkX2.PLAIN), XRange2(3, 5, MarkX2.PLAIN)),
        )
        assertEquals("<m>ab</m>c<m>de</m>f", r.marked)
        assertEquals(2, r.rangeCount)
    }

    /** 边界：高亮段内的标记字面量原样保留，不做正文转义。 */
    @Test
    fun highlightKeepsRawLiteral() {
        val r = SnippetX2.mark("ab</m>cd", listOf(XRange2(2, 7, MarkX2.PLAIN)))
        assertEquals("</m>cd", r.segments[1].text)
        assertTrue(r.segments[1].highlighted)
        assertEquals(0, r.escapedCount)
    }

    /** 边界：空区间列表原样透传全文，PLAIN，区间数 0。 */
    @Test
    fun emptyRangesPlainPassThrough() {
        val r = SnippetX2.mark("abcdef", emptyList())
        assertEquals("abcdef", r.marked)
        assertEquals(1, r.segments.size)
        assertEquals(0, r.rangeCount)
        assertEquals(MarkX2.PLAIN, r.mark)
    }

    // ---- 非法 ----

    /** 非法：唯一区间反转，合并后为空，回执判 INVALID。 */
    @Test
    fun reversedRangeDroppedInvalid() {
        val r = SnippetX2.mark("abcdef", listOf(XRange2(4, 2, MarkX2.PLAIN)))
        assertEquals("", r.marked)
        assertEquals(MarkX2.INVALID, r.mark)
    }

    /** 非法：空文本判 INVALID。 */
    @Test
    fun emptyTextInvalid() {
        val r = SnippetX2.mark("", listOf(XRange2(0, 1, MarkX2.PLAIN)))
        assertEquals("", r.marked)
        assertEquals(MarkX2.INVALID, r.mark)
    }

    /** 计数：累加器对账区间 2 / 合并段 1 / 钳制 1 / 非法 1；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = SnippetXStats2Recorder()
        recorder.recordResult(SnippetX2.mark("abcdef", listOf(XRange2(2, 4, MarkX2.PLAIN))))
        recorder.recordResult(SnippetX2.mark("abcdef", listOf(XRange2(-2, 2, MarkX2.PLAIN))))
        recorder.recordResult(SnippetX2.mark("abcdef", listOf(XRange2(4, 2, MarkX2.PLAIN))))
        recorder.recordMerge(SnippetX2.mergeRanges(listOf(XRange2(0, 4, MarkX2.PLAIN))))

        val s = recorder.snapshot()
        assertEquals(4, s.rounds)
        assertEquals(2, s.rangeCount)
        assertEquals(1, s.mergedCount)
        assertEquals(0, s.escapedCount)
        assertEquals(0, s.assumedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.invalidCount)

        val empty = SnippetXStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.rangeCount)
        assertEquals(0, empty.mergedCount)
        assertEquals(0, empty.escapedCount)
    }
}
