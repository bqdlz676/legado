package io.legado.app.core.a2.highlight2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * highlight2 三件（Term / Scan / HighlightStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：词条由词 + 样式 + 优先级构成，空词拒收；同词多条取高优先级
 * 标 merged；扫描多词重叠取最长，等长取先入标 tie；统计词条数、命中数、merged/tie
 * 计数与平均命中长度逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Highlight2Test {

    /** 非法：空白词条拒收，不进合并序列。 */
    @Test
    fun blankWordRejected() {
        val status = Terms.validate(HighlightTerm("   ", "style", 1))
        assertTrue(status is TermStatus.Rejected)
    }

    /** 正常：单条词条合并后 merged 为 false，来源数 1。 */
    @Test
    fun singleTermNotMerged() {
        val report = Terms.merge(listOf(HighlightTerm("甲", "s", 1)))
        assertEquals(1, report.terms.size)
        assertFalse(report.terms.first().merged)
        assertEquals(1, report.terms.first().sourceCount)
        assertEquals(0, report.rejectedCount)
    }

    /** 正常：同词多条取优先级高者胜出。 */
    @Test
    fun duplicateKeepsHigherPriority() {
        val report = Terms.merge(listOf(
            HighlightTerm("甲", "low", 1),
            HighlightTerm("甲", "high", 5),
        ))
        val winner = report.terms.first()
        assertEquals("high", winner.style)
        assertEquals(5, winner.priority)
        assertTrue(winner.merged)
        assertEquals(2, winner.sourceCount)
        assertEquals(1, report.mergedCount)
    }

    /** 边界：同词同级保留先入者，仍标 merged。 */
    @Test
    fun equalPriorityKeepsFirst() {
        val report = Terms.merge(listOf(
            HighlightTerm("甲", "first", 3),
            HighlightTerm("甲", "second", 3),
        ))
        assertEquals("first", report.terms.first().style)
        assertTrue(report.terms.first().merged)
    }

    /** 对账：空词拒收条数计入 rejectedCount，不进 terms。 */
    @Test
    fun rejectedCountCollected() {
        val report = Terms.merge(listOf(
            HighlightTerm("甲", "s", 1),
            HighlightTerm("", "s", 1),
            HighlightTerm("  ", "s", 1),
        ))
        assertEquals(1, report.terms.size)
        assertEquals(2, report.rejectedCount)
    }

    /** 正常：扫描命中词条单次出现位置。 */
    @Test
    fun scanFindsSingleOccurrence() {
        val terms = listOf(MergedTerm("甲", "s", 1, merged = false, sourceCount = 1))
        val hits = Highlighter.scan("甲乙丙", terms)
        assertEquals(1, hits.size)
        assertEquals(0, hits.first().start)
        assertEquals(1, hits.first().end)
        assertFalse(hits.first().tie)
    }

    /** 正常：同一词条多处出现全部命中。 */
    @Test
    fun scanFindsMultipleOccurrences() {
        val terms = listOf(MergedTerm("风", "s", 1, merged = false, sourceCount = 1))
        val hits = Highlighter.scan("风大风大", terms)
        assertEquals(2, hits.size)
        assertEquals(0, hits[0].start)
        assertEquals(2, hits[1].start)
    }

    /** 重叠：互相覆盖时取覆盖更长的命中。 */
    @Test
    fun overlapResolvesToLongerHit() {
        val terms = listOf(
            MergedTerm("三国", "s", 1, merged = false, sourceCount = 1),
            MergedTerm("三国演义", "s", 1, merged = false, sourceCount = 1),
        )
        val hits = Highlighter.scan("三国演义", terms)
        assertEquals(1, hits.size)
        assertEquals("三国演义", hits.first().word)
        // 依生产件半开区间口径：长度 = 词面字符数，「三国演义」4 字。
        assertEquals(4, hits.first().length)
    }

    /** 平局：等长重叠保留先入者，并把保留方标 tie。 */
    @Test
    fun equalLengthOverlapMarksTie() {
        val terms = listOf(
            MergedTerm("aba", "s", 1, merged = false, sourceCount = 1),
            MergedTerm("bab", "s", 1, merged = false, sourceCount = 1),
        )
        val hits = Highlighter.scan("ababa", terms)
        assertEquals(1, hits.size)
        assertEquals("aba", hits.first().word)
        assertTrue(hits.first().tie)
    }

    /** 兜底：空文本返空列表，不进入遍历。 */
    @Test
    fun emptyTextReturnsNoHits() {
        val terms = listOf(MergedTerm("甲", "s", 1, merged = false, sourceCount = 1))
        assertTrue(Highlighter.scan("", terms).isEmpty())
    }

    /** 正常：互不相交的命中全部保留。 */
    @Test
    fun disjointHitsBothKept() {
        val terms = listOf(
            MergedTerm("甲", "s", 1, merged = false, sourceCount = 1),
            MergedTerm("乙", "s", 1, merged = false, sourceCount = 1),
        )
        val hits = Highlighter.scan("甲 乙", terms)
        assertEquals(2, hits.size)
    }

    /** 对账：统计器计入词条数、命中数、merged/tie 与平均长度。 */
    @Test
    fun statsCountTermsHitsAndAverage() {
        val recorder = HighlightStatsRecorder()
        val report = Terms.merge(listOf(
            HighlightTerm("甲", "s", 1),
            HighlightTerm("甲", "s", 2),
            HighlightTerm("", "s", 1),
        ))
        val hits = Highlighter.scan("甲 乙", report.terms)
        recorder.record(report)
        recorder.record(hits)
        val stats = recorder.snapshot()
        assertEquals(1L, stats.termCount)
        assertEquals(1L, stats.hitCount)
        assertEquals(1L, stats.mergedCount)
        assertEquals(0L, stats.tieCount)
        assertEquals(1.0, stats.avgHitLength, 1e-9)
    }

    /** 兜底：无记录统计快照归零，与空基线一致。 */
    @Test
    fun emptyRecorderMatchesBaseline() {
        assertEquals(HighlightStats.Empty, HighlightStatsRecorder().snapshot())
    }
}
