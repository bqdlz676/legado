package io.legado.app.core.annotate.ranges

import io.legado.app.core.annotate.ranges.merge.MergePolicy
import io.legado.app.core.annotate.ranges.merge.RangeSegment
import io.legado.app.core.annotate.ranges.merge.RangeMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RangeMerger] 同章区间合并单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：半开区间合并、相接并 / 不并可选、零长剔除留痕、逆序归一、
 * 越界钳制、脏章序剔除、跨章不并、noteId 保留首个非空、同输入确定性。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class MergeTest {

    /** 夹具快捷构造段；章序 / 起点 / 终点 / 注 id 可覆写。 */
    private fun seg(
        chapter: Int = 0,
        start: Int,
        end: Int,
        noteId: String = "",
    ): RangeSegment = RangeSegment(chapter, start, end, noteId)

    /** 夹具快捷发起合并；策略可覆写，缺省相接并入 + 越界钳制。 */
    private fun merge(segments: List<RangeSegment>, policy: MergePolicy = MergePolicy.defaultPolicy()) =
        RangeMerger.merge(segments, policy)

    @Test
    fun `空表出空结果且计数归零`() {
        // 红点：空表走进合并分支产出幽灵段，或 inputCount 残留脏值。
        val outcome = merge(emptyList())
        assertEquals(0, outcome.segments.size)
        assertEquals(0, outcome.report.inputCount)
        assertEquals(0, outcome.report.outputCount)
    }

    @Test
    fun `两段真重叠合并为一段且终点取大者`() {
        // 红点：重叠段没并成两段，或终点取成较小者、noteId 被后段覆盖。
        val outcome = merge(listOf(seg(start = 0, end = 5, noteId = "a"), seg(start = 3, end = 10, noteId = "b")))
        assertEquals(1, outcome.segments.size)
        assertEquals(10, outcome.segments.first().end)
        assertEquals("a", outcome.segments.first().noteId)
    }

    @Test
    fun `相接段缺省并入同一段`() {
        // 红点：joinAdjacent 缺省 true 时相接被错判为不相交，输出两段。
        val outcome = merge(listOf(seg(start = 0, end = 4), seg(start = 4, end = 8)))
        assertEquals(1, outcome.segments.size)
        assertEquals(8, outcome.segments.first().end)
    }

    @Test
    fun `相接策略关闭时相接段保留两段`() {
        // 红点：joinAdjacent=false 仍把 end==start 的两段并入，违反「仅真重叠才并」口径。
        val policy = MergePolicy(joinAdjacent = false, clampToChapter = true, chapterLengths = emptyMap())
        val outcome = merge(listOf(seg(start = 0, end = 4), seg(start = 4, end = 8)), policy)
        assertEquals(2, outcome.segments.size)
        assertEquals(4, outcome.segments[1].start)
    }

    @Test
    fun `零长区间剔除并留痕`() {
        // 红点：零长段漏剔进输出，或 traces 为空导致处置不可追溯。
        val outcome = merge(listOf(seg(start = 2, end = 2, noteId = "z")))
        assertEquals(0, outcome.segments.size)
        assertEquals(1, outcome.report.zeroLengthDropped)
        assertEquals(1, outcome.report.traces.size)
    }

    @Test
    fun `逆序区间交换归一`() {
        // 红点：start>end 未交换，输出负长度段，或 reversedNormalized 未计数。
        val outcome = merge(listOf(seg(start = 7, end = 2)))
        assertEquals(1, outcome.segments.size)
        assertEquals(2, outcome.segments.first().start)
        assertEquals(7, outcome.segments.first().end)
        assertEquals(1, outcome.report.reversedNormalized)
    }

    @Test
    fun `越界段钳到章长内`() {
        // 红点：终点超出章长未钳，或钳制计数 / 留痕缺失。
        val policy = MergePolicy.defaultPolicy(chapterLengths = mapOf(0 to 10))
        val outcome = merge(listOf(seg(start = 8, end = 15)), policy)
        assertEquals(1, outcome.segments.size)
        assertEquals(10, outcome.segments.first().end)
        assertEquals(1, outcome.report.clampedCount)
    }

    @Test
    fun `负起点钳到 0`() {
        // 红点：负起点原样保留，输出负下标段。
        val outcome = merge(listOf(seg(start = -3, end = 4)))
        assertEquals(0, outcome.segments.first().start)
        assertEquals(1, outcome.report.clampedCount)
    }

    @Test
    fun `脏章序段剔除留痕`() {
        // 红点：chapterIndex<0 被当成合法段合并，invalidChapterDropped 未计数。
        val outcome = merge(listOf(seg(chapter = -1, start = 0, end = 4)))
        assertEquals(0, outcome.segments.size)
        assertEquals(1, outcome.report.invalidChapterDropped)
    }

    @Test
    fun `跨章段互不合并`() {
        // 红点：跨章段被并到同一区间，违反「合并只在同章内发生」口径。
        val outcome = merge(listOf(seg(chapter = 0, start = 0, end = 5), seg(chapter = 1, start = 0, end = 5)))
        assertEquals(2, outcome.segments.size)
        assertEquals(0, outcome.segments[0].chapterIndex)
        assertEquals(1, outcome.segments[1].chapterIndex)
    }

    @Test
    fun `钳后变零长的段按零长剔除`() {
        // 红点：章长 5、段 [6,9) 钳成 [5,5) 后仍留在输出，钳制与零长口径串线。
        val policy = MergePolicy.defaultPolicy(chapterLengths = mapOf(0 to 5))
        val outcome = merge(listOf(seg(start = 6, end = 9)), policy)
        assertEquals(0, outcome.segments.size)
        assertEquals(1, outcome.report.zeroLengthDropped)
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：合并含哈希 / 顺序不确定遍历，两次输出不等。
        val input = listOf(seg(start = 3, end = 6), seg(start = 0, end = 4), seg(start = 6, end = 8))
        val first = merge(input)
        val second = merge(input)
        assertEquals(first.segments, second.segments)
        assertEquals(first.report.traces, second.report.traces)
    }
}
