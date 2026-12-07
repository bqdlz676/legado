package io.legado.app.core.host.ribbonclip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绸夹状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbonclipHostTest {

    @Test
    fun `fresh host starts empty with zero force`() {
        val h = RibbonclipHost()
        assertEquals(RibbonclipStage.Empty, h.stage)
        assertEquals(0, h.state.force)
        assertFalse(h.state.injured)
        assertFalse(h.state.loose)
    }

    @Test
    fun `flush fit reads mid force and stays safe`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 50, thickness = 50, nowMs = 1000L))
        assertEquals(RibbonclipStage.Ready, h.stage)
        assertEquals(300, h.state.force)
        assertTrue(h.state.safe)
        assertFalse(h.state.injured)
        assertEquals(50, h.state.suggestedOpening)
    }

    @Test
    fun `moderate squeeze reads seven hundred force and stays safe`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 40, thickness = 50, nowMs = 1000L))
        assertEquals(700, h.state.force)
        assertTrue(h.state.safe)
        assertFalse(h.state.injured)
    }

    @Test
    fun `severe squeeze clamps force to one thousand and flags injured`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 70, thickness = 100, nowMs = 1000L))
        assertEquals(1000, h.state.force)
        assertTrue(h.state.injured)
        assertFalse(h.state.safe)
    }

    @Test
    fun `force exactly nine hundred is not injured`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 35, thickness = 50, nowMs = 1000L))
        assertEquals(900, h.state.force)
        assertFalse(h.state.injured)
        assertTrue(h.state.safe)
    }

    @Test
    fun `force above nine hundred flags injured`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 34, thickness = 50, nowMs = 1000L))
        assertEquals(940, h.state.force)
        assertTrue(h.state.injured)
    }

    @Test
    fun `wide loose clip reads zero force and flags loose`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 120, thickness = 20, nowMs = 1000L))
        assertEquals(0, h.state.force)
        assertTrue(h.state.loose)
        assertFalse(h.state.safe)
    }

    @Test
    fun `zero opening falls back to minimum and counts invalid`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 0, thickness = 50, nowMs = 1000L))
        assertEquals(1, h.state.spec.opening)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RibbonclipMark.INVALID, h.lastMark)
        assertEquals(RibbonclipStage.Degraded, h.stage)
    }

    @Test
    fun `negative opening falls back to minimum and counts invalid`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = -4, thickness = 50, nowMs = 1000L))
        assertEquals(1, h.state.spec.opening)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `oversized opening clamps to upper bound and counts clamped`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 500, thickness = 50, nowMs = 1000L))
        assertEquals(400, h.state.spec.opening)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RibbonclipMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `zero thickness enters failed and later events are rejected`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 30, thickness = 0, nowMs = 1000L))
        assertEquals(RibbonclipStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(RibbonclipEvent.Fit(opening = 50, thickness = 50, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonclipMark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative thickness enters failed`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 30, thickness = -2, nowMs = 1000L))
        assertEquals(RibbonclipStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `tune opening after fit updates force`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 50, thickness = 50, nowMs = 1000L))
        h.dispatch(RibbonclipEvent.TuneOpening(opening = 40, nowMs = 1001L))
        assertEquals(40, h.state.spec.opening)
        assertEquals(700, h.state.force)
    }

    @Test
    fun `tune before fit is rejected and stays empty`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.TuneOpening(opening = 40, nowMs = 1000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonclipMark.REJECTED, h.lastMark)
        assertEquals(RibbonclipStage.Empty, h.stage)
    }

    @Test
    fun `repeated identical fit is idempotent`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 50, thickness = 50, nowMs = 1000L))
        h.dispatch(RibbonclipEvent.Fit(opening = 50, thickness = 50, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(RibbonclipMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 50, thickness = 50, nowMs = 1000L))
        h.dispatch(RibbonclipEvent.Reset)
        assertEquals(RibbonclipStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(0, h.state.force)
    }

    @Test
    fun `suggested opening widens under injury and narrows when loose`() {
        val hurt = RibbonclipHost()
        hurt.dispatch(RibbonclipEvent.Fit(opening = 70, thickness = 100, nowMs = 1000L))
        assertEquals(103, hurt.state.suggestedOpening)
        val loose = RibbonclipHost()
        loose.dispatch(RibbonclipEvent.Fit(opening = 120, thickness = 20, nowMs = 1000L))
        assertEquals(1, loose.state.suggestedOpening)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = RibbonclipHost()
        h.dispatch(RibbonclipEvent.Fit(opening = 50, thickness = 50, nowMs = 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["successCount"])
        assertEquals(1000L, snap["lastStamp"])
        val emptySnap = RibbonclipStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
