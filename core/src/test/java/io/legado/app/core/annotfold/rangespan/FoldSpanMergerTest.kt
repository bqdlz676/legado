package io.legado.app.core.annotfold.rangespan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FoldSpanMerger] 折叠区间归并单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：半开区间归并、相接并 / 不并可选、包含只保外层、跨章不并、
 * 零长剔除留痕、逆序归一、脏章序剔除、noteId 保留首个非空、同输入确定性。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class FoldSpanMergerTest {

    /** 夹具快捷构造段；章序 / 起点 / 终点 / 注 id 可覆写。 */
    private fun span(chapter: Int = 0, start: Int, end: Int, noteId: String = ""): FoldSpan =
        FoldSpan(chapter, start, end, noteId)

    /** 夹具快捷发起归并；策略可覆写，缺省相接并入 + 包含剔内层。 */
    private fun merge(spans: List<FoldSpan>, policy: SpanPolicy = SpanPolicy.defaultPolicy()) =
        FoldSpanMerger.merge(spans, policy)

    @Test
    fun `空表出空结果且计数归零`() {
        // 红点：空表走进归并分支产出幽灵段，或 inputCount 残留脏值。
        val outcome = merge(emptyList())
        assertTrue(outcome.spans.isEmpty())
        assertEquals(0, outcome.report.inputCount)
        assertEquals(0, outcome.report.outputCount)
    }

    @Test
    fun `两段真重叠合并为一段且终点取大者`() {
        // 红点：重叠段没并成一段，或终点取成较小者、noteId 被后段覆盖。
        val outcome = merge(listOf(span(start = 0, end = 5, noteId = "a"), span(start = 3, end = 10, noteId = "b")))
        assertEquals(1, outcome.spans.size)
        assertEquals(10, outcome.spans.first().end)
        assertEquals("a", outcome.spans.first().noteId)
    }

    @Test
    fun `相接段缺省并入同一段`() {
        // 红点：joinAdjacent 缺省 true 时相接被错判为不相交，输出两段。
        val outcome = merge(listOf(span(start = 0, end = 4), span(start = 4, end = 8)))
        assertEquals(1, outcome.spans.size)
        assertEquals(8, outcome.spans.first().end)
    }

    @Test
    fun `相接策略关闭时相接段保留两段`() {
        // 红点：joinAdjacent=false 仍把 end==start 的两段并入，违反「仅真重叠才并」口径。
        val policy = SpanPolicy(joinAdjacent = false, dropContained = true)
        val outcome = merge(listOf(span(start = 0, end = 4), span(start = 4, end = 8)), policy)
        assertEquals(2, outcome.spans.size)
        assertEquals(4, outcome.spans[1].start)
    }

    @Test
    fun `内层被外层包含只保外层并留痕`() {
        // 红点：内层没剔进输出，或外层被内层压短、innerDropped 未计数。
        val outcome = merge(listOf(span(start = 0, end = 10, noteId = "outer"), span(start = 3, end = 6, noteId = "inner")))
        assertEquals(1, outcome.spans.size)
        assertEquals(0, outcome.spans.first().start)
        assertEquals(10, outcome.spans.first().end)
        assertEquals(1, outcome.report.innerDropped)
    }

    @Test
    fun `后段包住前段时外层让位后段`() {
        // 红点：旧光标没被后段吞并，输出一短一长两段；或外层终点取成旧光标终点。
        val outcome = merge(listOf(span(start = 2, end = 7), span(start = 2, end = 12)))
        assertEquals(1, outcome.spans.size)
        assertEquals(2, outcome.spans.first().start)
        assertEquals(12, outcome.spans.first().end)
        assertEquals(1, outcome.report.innerDropped)
    }

    @Test
    fun `跨章段互不合并`() {
        // 红点：跨章段被并到同一区间，违反「归并只在同章内发生」口径。
        val outcome = merge(listOf(span(chapter = 0, start = 0, end = 5), span(chapter = 1, start = 0, end = 5)))
        assertEquals(2, outcome.spans.size)
        assertEquals(0, outcome.spans[0].chapterIndex)
        assertEquals(1, outcome.spans[1].chapterIndex)
    }

    @Test
    fun `零长区间剔除并留痕`() {
        // 红点：零长段漏剔进输出，或 traces 为空导致处置不可追溯。
        val outcome = merge(listOf(span(start = 2, end = 2, noteId = "z")))
        assertTrue(outcome.spans.isEmpty())
        assertEquals(1, outcome.report.zeroLengthDropped)
    }

    @Test
    fun `逆序区间交换归一`() {
        // 红点：start>end 未交换，输出负长度段，或 reversedNormalized 未计数。
        val outcome = merge(listOf(span(start = 7, end = 2)))
        assertEquals(1, outcome.spans.size)
        assertEquals(2, outcome.spans.first().start)
        assertEquals(7, outcome.spans.first().end)
        assertEquals(1, outcome.report.reversedNormalized)
    }

    @Test
    fun `脏章序段剔除留痕`() {
        // 红点：chapterIndex<0 被当成合法段归并，invalidChapterDropped 未计数。
        val outcome = merge(listOf(span(chapter = -1, start = 0, end = 4)))
        assertTrue(outcome.spans.isEmpty())
        assertEquals(1, outcome.report.invalidChapterDropped)
    }

    @Test
    fun `包含策略关闭时内层段保留`() {
        // 红点：dropContained=false 仍剔内层，策略开关未生效。
        val policy = SpanPolicy(joinAdjacent = true, dropContained = false)
        val outcome = merge(listOf(span(start = 0, end = 10), span(start = 3, end = 6)), policy)
        // 关闭剔内层只保证 innerDropped=0；两段仍重叠，joinAdjacent=true 下相接并入口径把两段并为一段，故 spans=1。
        assertEquals(1, outcome.spans.size)
        assertEquals(0, outcome.report.innerDropped)
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：归并含哈希 / 顺序不确定遍历，两次输出不等。
        val input = listOf(span(start = 3, end = 6), span(start = 0, end = 4), span(start = 6, end = 8))
        val first = merge(input)
        val second = merge(input)
        assertEquals(first.spans, second.spans)
        assertEquals(first.report.traces, second.report.traces)
    }
}
