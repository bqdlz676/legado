package io.legado.app.core.glossary.match

import io.legado.app.core.glossary.term.TermEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 匹配 / 打分 / 精简测试。
 * 覆盖：长词优先、非重叠、start 升序、空词跳过、截断不限。
 */
class TermMatcherTest {

    private fun entry(id: String, word: String) = TermEntry(id, word, "", "", emptyList())

    @Test
    fun `finds single hit`() {
        val ranges = TermMatcher.findAll("阅读词汇", listOf(entry("1", "词汇")))
        assertEquals(1, ranges.size)
        assertEquals(2, ranges[0].start)
        assertEquals(4, ranges[0].end)
    }

    @Test
    fun `long word wins over short overlap`() {
        val ranges = TermMatcher.findAll(
            "中华人民共和国成立",
            listOf(entry("1", "中华"), entry("2", "中华人民共和国"))
        )
        assertEquals(1, ranges.size)
        assertEquals("2", ranges[0].termId)
    }

    @Test
    fun `non overlapping greedy skips blocked hit`() {
        val ranges = TermMatcher.findAll("ABC", listOf(entry("1", "AB"), entry("2", "BC")))
        assertEquals(1, ranges.size)
        assertEquals("1", ranges[0].termId)
    }

    @Test
    fun `results sorted by start ascending`() {
        val ranges = TermMatcher.findAll(
            "鱼米之乡 山清水秀",
            listOf(entry("1", "山清水秀"), entry("2", "鱼米之乡"))
        )
        assertEquals(2, ranges.size)
        assertTrue(ranges[0].start < ranges[1].start)
    }

    @Test
    fun `blank word skipped without infinite loop`() {
        assertTrue(TermMatcher.findAll("任意文本", listOf(entry("1", ""))).isEmpty())
    }

    @Test
    fun `whitespace only word skipped`() {
        assertTrue(TermMatcher.findAll("任意文本", listOf(entry("1", "   "))).isEmpty())
    }

    @Test
    fun `empty text yields empty`() {
        assertTrue(TermMatcher.findAll("", listOf(entry("1", "词"))).isEmpty())
    }

    @Test
    fun `missing term yields empty`() {
        assertTrue(TermMatcher.findAll("春夏秋冬", listOf(entry("1", "东南"))).isEmpty())
    }

    @Test
    fun `adjacent hits both kept`() {
        val ranges = TermMatcher.findAll("ABAB", listOf(entry("1", "AB")))
        assertEquals(2, ranges.size)
        assertEquals(0, ranges[0].start)
        assertEquals(2, ranges[1].start)
    }

    @Test
    fun `refiner truncates to maxCount`() {
        val ranges = listOf(MatchRange(0, 1, "1"), MatchRange(2, 3, "2"), MatchRange(4, 5, "3"))
        val refined = MatchRefiner.refine(ranges, 2)
        assertEquals(2, refined.size)
        assertEquals("1", refined[0].termId)
    }

    @Test
    fun `refiner maxCount zero means unlimited`() {
        val ranges = listOf(MatchRange(0, 1, "1"), MatchRange(2, 3, "2"))
        assertEquals(2, MatchRefiner.refine(ranges, 0).size)
    }

    @Test
    fun `refiner negative maxCount means unlimited`() {
        val ranges = listOf(MatchRange(0, 1, "1"), MatchRange(2, 3, "2"))
        assertEquals(2, MatchRefiner.refine(ranges, -3).size)
    }

    @Test
    fun `scorer longer hit scores higher`() {
        val short = MatchRange(0, 1, "1")
        val long = MatchRange(0, 3, "2")
        assertTrue(MatchScorer.score(long, "abcdef") > MatchScorer.score(short, "abcdef"))
    }

    @Test
    fun `scorer sentence start gets bonus`() {
        val atStart = MatchRange(0, 2, "1")
        val mid = MatchRange(3, 5, "2")
        val text = "句首词 中间词"
        assertTrue(MatchScorer.score(atStart, text) > MatchScorer.score(mid, text))
    }

    @Test
    fun `adjacent ranges do not overlap`() {
        val a = MatchRange(0, 2, "1")
        val b = MatchRange(2, 4, "2")
        assertFalse(a.overlaps(b))
    }
}
