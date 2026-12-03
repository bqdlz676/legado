package io.legado.app.ui.epub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB332 · EPUB 章节内跳转锚点定位与滚动偏移裁决单测（纯 JVM，只用 org.junit，
 * 不触 Android / Compose 运行时）。
 *
 * 覆盖口径：空白锚点 id（空串 / 纯空白）拒绝、空锚点表拒绝、章长为 0 拒绝、章长负值拒绝、
 * 锚点未命中回顶层、唯一命中定位、区间内偏移原样保留、零偏移保留、负偏移夹 0、偏移恰为
 * 章长夹尾、超章长夹尾、末位偏移不夹、重复 id 取首现且忽略次条位置、他 id 重复不影响
 * 唯一匹配、锚点基准偏移为负拒绝、基准偏移越尾拒绝、回顶层不受负请求偏移影响、同输入
 * 确定性复现、命中态原样带出锚点 id、夹尾后落点等于末位。断言全部针对真实裁决字段，
 * 不断言恒真、不只断非空。
 */
class EpubAnchorResolverTest {

    private fun resolve(
        anchors: List<AnchorEntry>,
        anchorId: String,
        chapterLength: Int,
        requestedOffset: Int,
    ): EpubAnchorState = EpubAnchorResolver.resolve(anchors, anchorId, chapterLength, requestedOffset)

    private fun entry(id: String, position: Int) = AnchorEntry(id = id, position = position)

    private fun locatedOf(state: EpubAnchorState): EpubAnchorState.Located {
        assertTrue("应落已定位态，实际 $state", state is EpubAnchorState.Located)
        return state as EpubAnchorState.Located
    }

    private fun fallbackOf(state: EpubAnchorState): EpubAnchorState.FallbackTop {
        assertTrue("应落回退顶层态，实际 $state", state is EpubAnchorState.FallbackTop)
        return state as EpubAnchorState.FallbackTop
    }

    private fun rejectedOf(state: EpubAnchorState): EpubAnchorState.Rejected {
        assertTrue("应落拒绝态，实际 $state", state is EpubAnchorState.Rejected)
        return state as EpubAnchorState.Rejected
    }

    private val sampleTable: List<AnchorEntry> = listOf(
        entry("chap-1", 0),
        entry("sec-a", 120),
        entry("sec-b", 360),
    )

    @Test
    fun `空白锚点 id 空串拒绝`() {
        val state = resolve(sampleTable, "", chapterLength = 500, requestedOffset = 10)
        val rejected = rejectedOf(state)
        assertEquals(AnchorRejectReason.BLANK_ANCHOR_ID, rejected.reason)
    }

    @Test
    fun `空白锚点 id 纯空白拒绝`() {
        val state = resolve(sampleTable, "   ", chapterLength = 500, requestedOffset = 10)
        val rejected = rejectedOf(state)
        assertEquals(AnchorRejectReason.BLANK_ANCHOR_ID, rejected.reason)
    }

    @Test
    fun `空锚点表拒绝`() {
        val state = resolve(emptyList(), "sec-a", chapterLength = 500, requestedOffset = 10)
        val rejected = rejectedOf(state)
        assertEquals(AnchorRejectReason.EMPTY_ANCHOR_TABLE, rejected.reason)
    }

    @Test
    fun `章长为 0 拒绝`() {
        val state = resolve(sampleTable, "sec-a", chapterLength = 0, requestedOffset = 10)
        val rejected = rejectedOf(state)
        assertEquals(AnchorRejectReason.EMPTY_CHAPTER, rejected.reason)
    }

    @Test
    fun `章长负值拒绝`() {
        val state = resolve(sampleTable, "sec-a", chapterLength = -12, requestedOffset = 10)
        val rejected = rejectedOf(state)
        assertEquals(AnchorRejectReason.INVALID_CHAPTER_LENGTH, rejected.reason)
    }

    @Test
    fun `锚点未命中回顶层偏移 0`() {
        val state = resolve(sampleTable, "sec-z", chapterLength = 500, requestedOffset = 10)
        val fallback = fallbackOf(state)
        assertEquals(0, fallback.finalOffset)
        assertEquals("sec-z", fallback.anchorId)
    }

    @Test
    fun `唯一命中定位到锚点基准偏移`() {
        val state = resolve(sampleTable, "sec-a", chapterLength = 500, requestedOffset = 120)
        val located = locatedOf(state)
        assertEquals("sec-a", located.anchorId)
        assertEquals(120, located.anchorPosition)
        assertEquals(AnchorMatch.UNIQUE, located.match)
        assertEquals(1, located.occurrenceCount)
    }

    @Test
    fun `区间内偏移原样保留不夹取`() {
        val state = resolve(sampleTable, "sec-b", chapterLength = 500, requestedOffset = 360)
        val located = locatedOf(state)
        assertEquals(OffsetClamp.NONE, located.clamp)
        assertEquals(360, located.finalOffset)
    }

    @Test
    fun `零偏移原样保留`() {
        val state = resolve(sampleTable, "chap-1", chapterLength = 500, requestedOffset = 0)
        val located = locatedOf(state)
        assertEquals(OffsetClamp.NONE, located.clamp)
        assertEquals(0, located.finalOffset)
    }

    @Test
    fun `负偏移夹到起点 0`() {
        val state = resolve(sampleTable, "sec-a", chapterLength = 500, requestedOffset = -30)
        val located = locatedOf(state)
        assertEquals(OffsetClamp.TO_ZERO, located.clamp)
        assertEquals(0, located.finalOffset)
    }

    @Test
    fun `偏移恰为章长夹到末位`() {
        val state = resolve(sampleTable, "sec-b", chapterLength = 500, requestedOffset = 500)
        val located = locatedOf(state)
        assertEquals(OffsetClamp.TO_TAIL, located.clamp)
        assertEquals(499, located.finalOffset)
    }

    @Test
    fun `超章长偏移夹到末位`() {
        val state = resolve(sampleTable, "sec-b", chapterLength = 500, requestedOffset = 870)
        val located = locatedOf(state)
        assertEquals(OffsetClamp.TO_TAIL, located.clamp)
        assertEquals(499, located.finalOffset)
    }

    @Test
    fun `末位偏移不夹取`() {
        val state = resolve(sampleTable, "sec-b", chapterLength = 500, requestedOffset = 499)
        val located = locatedOf(state)
        assertEquals(OffsetClamp.NONE, located.clamp)
        assertEquals(499, located.finalOffset)
    }

    @Test
    fun `重复 id 取首现位置并留痕条数`() {
        val table = listOf(
            entry("dup", 90),
            entry("dup", 420),
            entry("other", 200),
        )
        val state = resolve(table, "dup", chapterLength = 500, requestedOffset = 90)
        val located = locatedOf(state)
        assertEquals(AnchorMatch.DUPLICATE_FIRST, located.match)
        assertEquals(2, located.occurrenceCount)
        assertEquals(90, located.anchorPosition)
    }

    @Test
    fun `重复 id 忽略次条记录位置`() {
        val table = listOf(
            entry("dup", 90),
            entry("dup", 420),
        )
        val state = resolve(table, "dup", chapterLength = 500, requestedOffset = 90)
        val located = locatedOf(state)
        assertTrue("首现位置不得取次条 420", located.anchorPosition != 420)
        assertEquals(90, located.anchorPosition)
    }

    @Test
    fun `他 id 重复不影响目标唯一匹配`() {
        val table = listOf(
            entry("dup", 90),
            entry("dup", 420),
            entry("target", 250),
        )
        val state = resolve(table, "target", chapterLength = 500, requestedOffset = 250)
        val located = locatedOf(state)
        assertEquals(AnchorMatch.UNIQUE, located.match)
        assertEquals(1, located.occurrenceCount)
        assertEquals(250, located.anchorPosition)
    }

    @Test
    fun `锚点基准偏移为负拒绝`() {
        val table = listOf(entry("bad", -5))
        val state = resolve(table, "bad", chapterLength = 500, requestedOffset = 10)
        val rejected = rejectedOf(state)
        assertEquals(AnchorRejectReason.DIRTY_ANCHOR_POSITION, rejected.reason)
    }

    @Test
    fun `锚点基准偏移越尾拒绝`() {
        val table = listOf(entry("bad", 500))
        val state = resolve(table, "bad", chapterLength = 500, requestedOffset = 10)
        val rejected = rejectedOf(state)
        assertEquals(AnchorRejectReason.DIRTY_ANCHOR_POSITION, rejected.reason)
    }

    @Test
    fun `回顶层不受负请求偏移影响`() {
        val state = resolve(sampleTable, "sec-z", chapterLength = 500, requestedOffset = -40)
        val fallback = fallbackOf(state)
        assertEquals(0, fallback.finalOffset)
    }

    @Test
    fun `同输入两次裁决逐字段一致`() {
        val first = resolve(sampleTable, "sec-a", chapterLength = 500, requestedOffset = 130)
        val second = resolve(sampleTable, "sec-a", chapterLength = 500, requestedOffset = 130)
        assertEquals(first, second)
    }

    @Test
    fun `命中态原样带出目标锚点 id`() {
        val state = resolve(sampleTable, "sec-b", chapterLength = 500, requestedOffset = 360)
        val located = locatedOf(state)
        assertEquals("sec-b", located.anchorId)
    }

    @Test
    fun `夹尾后落点等于章节末位`() {
        val state = resolve(sampleTable, "sec-a", chapterLength = 320, requestedOffset = 999)
        val located = locatedOf(state)
        assertEquals(319, located.finalOffset)
        assertEquals(OffsetClamp.TO_TAIL, located.clamp)
    }
}
