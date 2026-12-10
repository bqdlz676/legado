package io.legado.app.core.host.pagefooter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 页脚装配状态机单测：断言均为具体值——改坏行为即变红。 */
class PagefooterHostTest {

    private fun host() = PagefooterHost()

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(FooterStage.Empty, h.stage)
        assertEquals("", h.state.composed)
        assertTrue(h.state.segments.isEmpty())
    }

    @Test
    fun `all segments fit and ready`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 400, 6, 120, 10, 1000L))
        assertEquals(FooterStage.Ready, h.stage)
        assertEquals("p2/5 40% 剩6分", h.state.composed)
        assertEquals(3, h.state.segments.size)
    }

    @Test
    fun `progress and remain dropped when slots tight`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 400, 6, 50, 10, 1000L))
        assertEquals(FooterStage.Degraded, h.stage)
        assertEquals(listOf("progress", "remain"), h.state.droppedRoles)
        assertEquals(1, h.state.segments.size)
        assertEquals("page", h.state.segments[0].role)
    }

    @Test
    fun `anchor segment truncated to avail slots`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 400, 6, 30, 10, 1000L))
        assertEquals(FooterMark.TRUNCATED, h.lastMark)
        val seg = h.state.segments[0]
        assertTrue(seg.truncated)
        assertEquals(3, seg.kept)
        assertEquals(3, seg.cutAt)
        assertEquals("p2/", h.state.composed)
    }

    @Test
    fun `total zero lands empty`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(0, 0, 0, 0, 120, 10, 1000L))
        assertEquals(FooterStage.Empty, h.stage)
        assertTrue(h.state.segments.isEmpty())
    }

    @Test
    fun `negative current page rejects as invalid`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(-1, 5, 400, 6, 120, 10, 1000L))
        assertEquals(FooterStage.Failed, h.stage)
        assertEquals(FooterMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative total pages rejects as invalid`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, -5, 400, 6, 120, 10, 1000L))
        assertEquals(FooterStage.Failed, h.stage)
        assertEquals(FooterMark.INVALID, h.lastMark)
    }

    @Test
    fun `progress above per mille rejects as invalid`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 1001, 6, 120, 10, 1000L))
        assertEquals(FooterStage.Failed, h.stage)
        assertEquals(FooterMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative remain minutes rejects as invalid`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 400, -3, 120, 10, 1000L))
        assertEquals(FooterStage.Failed, h.stage)
        assertEquals(FooterMark.INVALID, h.lastMark)
    }

    @Test
    fun `zero font size rejects as invalid`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 400, 6, 120, 0, 1000L))
        assertEquals(FooterStage.Failed, h.stage)
        assertEquals(FooterMark.INVALID, h.lastMark)
    }

    @Test
    fun `progress per mille renders integer percent`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 250, 6, 120, 10, 1000L))
        assertEquals("25%", h.state.segments[1].original)
    }

    @Test
    fun `stats snapshot keeps retained and segment counts`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 400, 6, 120, 10, 1000L))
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
        h.dispatch(FooterEvent.Fail("footer-crash"))
        assertEquals(FooterStage.Failed, h.stage)
        assertEquals("footer-crash", h.reason)
    }

    @Test
    fun `reset returns to empty stage`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 400, 6, 120, 10, 1000L))
        h.dispatch(FooterEvent.Reset)
        assertEquals(FooterStage.Empty, h.stage)
        assertEquals("", h.state.composed)
    }

    @Test
    fun `zero width slots lands empty`() {
        val h = host()
        h.dispatch(FooterEvent.Assemble(2, 5, 400, 6, 5, 10, 1000L))
        assertEquals(FooterStage.Empty, h.stage)
        assertEquals(FooterMark.EMPTY, h.lastMark)
        assertEquals("footer-zero-width", h.lastHint)
        assertTrue(h.state.segments.isEmpty())
        assertEquals(0, h.state.availChars)
    }

    @Test
    fun `dropped mark hint and fail reset clear`() {
        val tight = host()
        tight.dispatch(FooterEvent.Assemble(2, 5, 400, 6, 50, 10, 1000L))
        assertEquals(FooterMark.DROPPED, tight.lastMark)
        assertEquals("footer-segment-dropped", tight.lastHint)
        assertEquals("", tight.reason)
        assertEquals(2, tight.stats.droppedCount)
        assertEquals(1, tight.stats.retainedCount)

        val failed = host()
        failed.dispatch(FooterEvent.Fail("footer-crash"))
        assertEquals(FooterMark.FAILED, failed.lastMark)
        assertEquals("footer-failed", failed.lastHint)

        failed.dispatch(FooterEvent.Reset)
        assertEquals(FooterMark.PLAIN, failed.lastMark)
        assertEquals("", failed.lastHint)
        assertEquals("", failed.reason)
    }
}
