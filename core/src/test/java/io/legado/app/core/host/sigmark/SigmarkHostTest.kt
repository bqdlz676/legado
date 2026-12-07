package io.legado.app.core.host.sigmark

import io.legado.app.core.host.sigmark.SigMarkEvent
import io.legado.app.core.host.sigmark.SigMarkMark
import io.legado.app.core.host.sigmark.SigMarkStage
import io.legado.app.core.host.sigmark.SigmarkHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折标档位状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SigmarkHostTest {

    private fun layout(sigNo: Int, pagesPerSig: Int, nowMs: Long = 0L) =
        SigMarkEvent.Layout(sigNo = sigNo, pagesPerSig = pagesPerSig, nowMs = nowMs)

    @Test
    fun `ready first signature sixteen pages`() {
        val h = SigmarkHost()
        h.dispatch(layout(1, 16))
        assertEquals(0, h.state.pagesBefore)
        assertEquals(1, h.state.markSlot)
        assertEquals(1, h.state.tier.step)
        assertEquals(1, h.state.tier.lower)
        assertEquals(16, h.state.tier.upper)
        assertEquals("1×16页档", h.state.tier.name)
        assertFalse(h.state.remarkNeeded)
        assertEquals(SigMarkStage.Ready, h.stage)
        assertEquals(SigMarkMark.READY, h.lastMark)
    }

    @Test
    fun `second signature accumulates pages before`() {
        val h = SigmarkHost()
        h.dispatch(layout(2, 16))
        assertEquals(16, h.state.pagesBefore)
        assertEquals(2, h.state.markSlot)
        assertFalse(h.state.remarkNeeded)
    }

    @Test
    fun `fourth signature forty eight pages before`() {
        val h = SigmarkHost()
        h.dispatch(layout(4, 16))
        assertEquals(48, h.state.pagesBefore)
        assertEquals(4, h.state.markSlot)
    }

    @Test
    fun `ladder step two for twenty pages`() {
        val h = SigmarkHost()
        h.dispatch(layout(1, 20))
        assertEquals(2, h.state.tier.step)
        assertEquals(17, h.state.tier.lower)
        assertEquals(32, h.state.tier.upper)
        assertEquals("2×16页档", h.state.tier.name)
    }

    @Test
    fun `ladder step three for forty pages`() {
        val h = SigmarkHost()
        h.dispatch(layout(1, 40))
        assertEquals(3, h.state.tier.step)
        assertEquals(33, h.state.tier.lower)
        assertEquals(48, h.state.tier.upper)
    }

    @Test
    fun `signature beyond limit needs remark`() {
        val h = SigmarkHost()
        h.dispatch(layout(33, 16))
        assertTrue(h.state.remarkNeeded)
        assertEquals(SigMarkStage.Degraded, h.stage)
        assertEquals(SigMarkMark.REMARK, h.lastMark)
        assertEquals("sig-mark-remark", h.lastHint)
    }

    @Test
    fun `signature thirty two stays ready`() {
        val h = SigmarkHost()
        h.dispatch(layout(32, 16))
        assertFalse(h.state.remarkNeeded)
        assertEquals(SigMarkStage.Ready, h.stage)
    }

    @Test
    fun `sig zero falls empty`() {
        val h = SigmarkHost()
        h.dispatch(layout(0, 16))
        assertEquals(SigMarkStage.Empty, h.stage)
        assertEquals(SigMarkMark.SIG_ZERO, h.lastMark)
        assertEquals("sig-mark-sig-zero", h.lastHint)
        assertEquals(0, h.state.markSlot)
    }

    @Test
    fun `pages zero falls empty`() {
        val h = SigmarkHost()
        h.dispatch(layout(5, 0))
        assertEquals(SigMarkStage.Empty, h.stage)
        assertEquals(SigMarkMark.PAGES_ZERO, h.lastMark)
        assertEquals("sig-mark-pages-zero", h.lastHint)
        assertEquals(0, h.state.tier.step)
    }

    @Test
    fun `negative sig fails`() {
        val h = SigmarkHost()
        h.dispatch(layout(-1, 16))
        assertEquals(SigMarkStage.Failed, h.stage)
        assertEquals(SigMarkMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative pages fails`() {
        val h = SigmarkHost()
        h.dispatch(layout(3, -4))
        assertEquals(SigMarkStage.Failed, h.stage)
        assertEquals(SigMarkMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `reset clears result`() {
        val h = SigmarkHost()
        h.dispatch(layout(3, 16))
        h.dispatch(SigMarkEvent.Reset)
        assertEquals(0, h.state.sigNo)
        assertEquals(0, h.state.markSlot)
        assertEquals(SigMarkStage.Empty, h.stage)
        assertEquals("", h.lastHint)
    }

    @Test
    fun `stats accumulate events and remarks`() {
        val h = SigmarkHost()
        h.dispatch(layout(33, 16))
        h.dispatch(layout(33, 16))
        h.dispatch(layout(1, 16))
        assertEquals(3, h.stats.eventTotal)
        assertEquals(2, h.stats.remarkCount)
        assertEquals(3, h.stats.sigTotal)
        assertEquals(48, h.stats.pageTotal)
    }

    @Test
    fun `snapshot keys match counts`() {
        val h = SigmarkHost()
        h.dispatch(layout(2, 16))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["remarkCount"])
        assertEquals(1, snap["sigTotal"])
    }

    @Test
    fun `large sig before pages slot`() {
        val h = SigmarkHost()
        h.dispatch(layout(10, 24))
        assertEquals(216, h.state.pagesBefore)
        assertEquals(14, h.state.markSlot)
    }

    @Test
    fun `empty state does not divide by zero`() {
        val h = SigmarkHost()
        h.dispatch(layout(7, 0))
        assertEquals(SigMarkStage.Empty, h.stage)
        assertEquals("", h.state.tier.name)
        assertEquals(0, h.state.pagesBefore)
    }
}
