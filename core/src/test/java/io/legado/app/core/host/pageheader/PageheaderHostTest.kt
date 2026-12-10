package io.legado.app.core.host.pageheader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 页眉装配状态机单测：断言均为具体值——改坏行为即变红。 */
class PageheaderHostTest {

    private fun host() = PageheaderHost()

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(HeaderStage.Empty, h.stage)
        assertEquals("", h.state.composed)
        assertTrue(h.state.segments.isEmpty())
    }

    @Test
    fun `all three segments fit and ready`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("录", "卷一", 1, 120, 10, 1000L))
        assertEquals(HeaderStage.Ready, h.stage)
        assertEquals("录 卷一 第1章", h.state.composed)
        assertEquals(3, h.state.segments.size)
    }

    @Test
    fun `book and order dropped when slots tight`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("沧海录", "第一章风起", 3, 70, 10, 1000L))
        assertEquals(HeaderStage.Degraded, h.stage)
        assertEquals(listOf("book", "order"), h.state.droppedRoles)
        assertEquals(1, h.state.segments.size)
        assertEquals("chapter", h.state.segments[0].role)
    }

    @Test
    fun `anchor segment truncated to avail slots`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("沧海录", "第一章风起", 3, 40, 10, 1000L))
        assertEquals(HeaderMark.TRUNCATED, h.lastMark)
        val seg = h.state.segments[0]
        assertTrue(seg.truncated)
        assertEquals(4, seg.kept)
        assertEquals(4, seg.cutAt)
        assertEquals("第一章风", h.state.composed)
    }

    @Test
    fun `all empty inputs land empty`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("   ", "", 0, 100, 10, 1000L))
        assertEquals(HeaderStage.Empty, h.stage)
        assertTrue(h.state.segments.isEmpty())
    }

    @Test
    fun `zero width lands empty`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("录", "卷一", 1, 5, 10, 1000L))
        assertEquals(HeaderStage.Empty, h.stage)
        assertEquals(0, h.state.availChars)
    }

    @Test
    fun `negative width rejects as invalid`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("录", "卷一", 1, -1, 10, 1000L))
        assertEquals(HeaderStage.Failed, h.stage)
        assertEquals(HeaderMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero font size rejects as invalid`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("录", "卷一", 1, 100, 0, 1000L))
        assertEquals(HeaderStage.Failed, h.stage)
        assertEquals(HeaderMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative chapter order rejects as invalid`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("录", "卷一", -2, 100, 10, 1000L))
        assertEquals(HeaderStage.Failed, h.stage)
        assertEquals(HeaderMark.INVALID, h.lastMark)
    }

    @Test
    fun `order zero is omitted but book and chapter kept`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("录", "卷一", 0, 100, 10, 1000L))
        assertEquals(HeaderStage.Ready, h.stage)
        assertEquals(listOf("book", "chapter"), h.state.segments.map { it.role })
    }

    @Test
    fun `stats snapshot keeps retained and segment counts`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("录", "卷一", 1, 120, 10, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(3, snap["retainedCount"])
        assertEquals(3, snap["segmentCount"])
        assertEquals(0, snap["droppedCount"])
        assertEquals(0, snap["truncatedCount"])
    }

    @Test
    fun `fail event lands in failed stage`() {
        val h = host()
        h.dispatch(HeaderEvent.Fail("header-crash"))
        assertEquals(HeaderStage.Failed, h.stage)
        assertEquals("header-crash", h.reason)
    }

    @Test
    fun `reset returns to empty stage`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("录", "卷一", 1, 120, 10, 1000L))
        h.dispatch(HeaderEvent.Reset)
        assertEquals(HeaderStage.Empty, h.stage)
        assertEquals("", h.state.composed)
    }

    @Test
    fun `only book non-empty keeps book segment`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("孤本", "", 0, 100, 10, 1000L))
        assertEquals(HeaderStage.Ready, h.stage)
        assertEquals("book", h.state.segments[0].role)
        assertEquals(2, h.state.segments[0].kept)
    }

    @Test
    fun `dropped mark hint and counters`() {
        val h = host()
        h.dispatch(HeaderEvent.Assemble("沧海录", "第一章风起", 3, 70, 10, 1000L))
        assertEquals(HeaderMark.DROPPED, h.lastMark)
        assertEquals("header-segment-dropped", h.lastHint)
        assertEquals("", h.reason)
        assertEquals(2, h.stats.droppedCount)
        assertEquals(1, h.stats.retainedCount)
    }

    @Test
    fun `fail reset clear hint and empty state hints`() {
        val failed = host()
        failed.dispatch(HeaderEvent.Fail("header-crash"))
        assertEquals(HeaderMark.FAILED, failed.lastMark)
        assertEquals("header-failed", failed.lastHint)

        failed.dispatch(HeaderEvent.Reset)
        assertEquals(HeaderMark.PLAIN, failed.lastMark)
        assertEquals("", failed.lastHint)
        assertEquals("", failed.reason)

        val allEmpty = host()
        allEmpty.dispatch(HeaderEvent.Assemble("   ", "", 0, 100, 10, 1000L))
        assertEquals("header-all-empty", allEmpty.lastHint)

        val zeroWidth = host()
        zeroWidth.dispatch(HeaderEvent.Assemble("录", "卷一", 1, 5, 10, 1000L))
        assertEquals("header-zero-width", zeroWidth.lastHint)
    }
}
