package io.legado.app.core.host.pageturn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 翻页进度状态机单测：断言均为具体值——改坏行为即变红。 */
class PageturnHostTest {

    private fun host() = PageturnHost()

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertEquals(TurnStage.Empty, h.stage)
        assertEquals(0, h.state.progressPercent)
        assertFalse(h.state.clamped)
    }

    @Test
    fun `first page reports zero percent and full remaining`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(0, 10, 0, 5, 1000L))
        assertEquals(TurnStage.Ready, h.stage)
        assertEquals(0, h.state.progressPercent)
        assertEquals(10, h.state.remainingPages)
    }

    @Test
    fun `middle page percent and remaining match`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(3, 10, 2, 5, 1000L))
        assertEquals(30, h.state.progressPercent)
        assertEquals(7, h.state.remainingPages)
    }

    @Test
    fun `last page reports full percent and zero remaining`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(10, 10, 5, 5, 1000L))
        assertEquals(100, h.state.progressPercent)
        assertEquals(0, h.state.remainingPages)
    }

    @Test
    fun `negative current clamps to zero and degrades`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(-4, 10, 0, 5, 1000L))
        assertEquals(TurnStage.Degraded, h.stage)
        assertTrue(h.state.clamped)
        assertEquals(0, h.state.progressPercent)
        assertEquals(10, h.state.remainingPages)
    }

    @Test
    fun `current above total clamps to total and degrades`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(14, 10, 0, 5, 1000L))
        assertEquals(TurnStage.Degraded, h.stage)
        assertEquals(100, h.state.progressPercent)
        assertEquals(0, h.state.remainingPages)
    }

    @Test
    fun `chapter offset percent matches integer arithmetic`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(1, 10, 2, 5, 1000L))
        assertEquals(40, h.state.chapterPercent)
    }

    @Test
    fun `chapter offset above chapter total clamps`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(1, 10, 9, 5, 1000L))
        assertTrue(h.state.clamped)
        assertEquals(100, h.state.chapterPercent)
    }

    @Test
    fun `zero total lands in empty stage with zeros`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(0, 0, 0, 0, 1000L))
        assertEquals(TurnStage.Empty, h.stage)
        assertEquals(0, h.state.progressPercent)
        assertEquals(0, h.state.remainingPages)
    }

    @Test
    fun `negative total rejects as invalid`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(1, -3, 0, 5, 1000L))
        assertEquals(TurnStage.Failed, h.stage)
        assertEquals(TurnMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative chapter total rejects as invalid`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(1, 10, 0, -2, 1000L))
        assertEquals(TurnStage.Failed, h.stage)
        assertTrue(h.reason.isNotBlank())
    }

    @Test
    fun `fail event lands in failed stage`() {
        val h = host()
        h.dispatch(TurnEvent.Fail("turn-crash"))
        assertEquals(TurnStage.Failed, h.stage)
        assertEquals("turn-crash", h.reason)
    }

    @Test
    fun `reset returns to empty stage`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(3, 10, 2, 5, 1000L))
        h.dispatch(TurnEvent.Reset)
        assertEquals(TurnStage.Empty, h.stage)
        assertEquals(0, h.state.progressPercent)
        assertFalse(h.state.clamped)
    }

    @Test
    fun `snapshot keeps latest percent and remaining`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(3, 10, 2, 5, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(30, snap["progressSnap"])
        assertEquals(7, snap["remainingSnap"])
    }

    @Test
    fun `ready clears hint and reason`() {
        val h = host()
        h.dispatch(TurnEvent.Progress(3, 10, 2, 5, 1000L))
        assertEquals(TurnMark.PLAIN, h.lastMark)
        assertEquals("", h.lastHint)
        assertEquals("", h.reason)
    }

    @Test
    fun `fail reset clear hint and invalid reason`() {
        val failed = host()
        failed.dispatch(TurnEvent.Fail("turn-crash"))
        assertEquals(TurnMark.FAILED, failed.lastMark)
        assertEquals("turn-failed", failed.lastHint)

        failed.dispatch(TurnEvent.Reset)
        assertEquals(TurnMark.PLAIN, failed.lastMark)
        assertEquals("", failed.lastHint)
        assertEquals("", failed.reason)

        val bad = host()
        bad.dispatch(TurnEvent.Progress(1, -3, 0, 5, 1000L))
        assertEquals("page-bound-negative", bad.reason)
        assertEquals(1, bad.stats.invalidCount)
    }
}
