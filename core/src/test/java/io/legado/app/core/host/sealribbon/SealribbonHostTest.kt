package io.legado.app.core.host.sealribbon

import io.legado.app.core.host.sealribbon.SealribbonEvent
import io.legado.app.core.host.sealribbon.SealribbonHost
import io.legado.app.core.host.sealribbon.SealribbonMark
import io.legado.app.core.host.sealribbon.SealribbonStage
import io.legado.app.core.host.sealribbon.SealribbonStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印绶状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SealribbonHostTest {

    @Test
    fun `fresh host starts unanchored with zero hang ms`() {
        val h = SealribbonHost()
        assertEquals(SealribbonStage.Empty, h.stage)
        assertFalse(h.state.anchored)
        assertEquals(0L, h.state.drop.hangMs)
        assertEquals(0f, h.state.drop.angleDeg, 1e-4f)
    }

    @Test
    fun `hang valid weight computes weight only angle`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(60f))
        assertEquals(SealribbonStage.Ready, h.stage)
        assertTrue(h.state.anchored)
        assertEquals(9f, h.state.drop.angleDeg, 1e-4f)
    }

    @Test
    fun `weight out of range is clamped both sides`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(1f))
        assertEquals(5f, h.state.drop.weightG, 1e-4f)
        assertEquals(0.75f, h.state.drop.angleDeg, 1e-4f)
        h.dispatch(SealribbonEvent.Hang(200f))
        assertEquals(120f, h.state.drop.weightG, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(SealribbonMark.CLAMPED, h.lastMark)
        assertEquals(SealribbonStage.Degraded, h.stage)
    }

    @Test
    fun `positive tick accumulates hang ms and raises angle`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(60f))
        h.dispatch(SealribbonEvent.Tick(60000L))
        assertEquals(60000L, h.state.drop.hangMs)
        assertEquals(11f, h.state.drop.angleDeg, 1e-4f)
    }

    @Test
    fun `non positive tick is rejected without accumulation`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(60f))
        h.dispatch(SealribbonEvent.Tick(0L))
        h.dispatch(SealribbonEvent.Tick(-5L))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(SealribbonMark.REJECTED, h.lastMark)
        assertEquals(0L, h.state.drop.hangMs)
    }

    @Test
    fun `tick while unanchored is noop`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Tick(1000L))
        assertEquals(1, h.stats.noopCount)
        assertEquals(SealribbonMark.NOOP, h.lastMark)
        assertEquals(SealribbonStage.Empty, h.stage)
        assertEquals(0L, h.state.drop.hangMs)
    }

    @Test
    fun `unhang zeroes hang ms but keeps weight`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(60f))
        h.dispatch(SealribbonEvent.Tick(30000L))
        h.dispatch(SealribbonEvent.Unhang)
        assertFalse(h.state.anchored)
        assertEquals(0L, h.state.drop.hangMs)
        assertEquals(60f, h.state.drop.weightG, 1e-4f)
        assertEquals(1, h.stats.unhungCount)
        assertEquals(SealribbonMark.UNHUNG, h.lastMark)
        assertEquals(SealribbonStage.Empty, h.stage)
    }

    @Test
    fun `unhang while already unanchored is rejected`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Unhang)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SealribbonMark.REJECTED, h.lastMark)
    }

    @Test
    fun `angle is capped at eighteen degrees`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(120f))
        h.dispatch(SealribbonEvent.Tick(3_600_000L))
        assertEquals(18f, h.state.drop.angleDeg, 1e-4f)
    }

    @Test
    fun `non finite weight enters failed with reason`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(Float.NaN))
        assertEquals(SealribbonStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to unanchored sentinel`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(60f))
        h.dispatch(SealribbonEvent.Tick(1000L))
        h.dispatch(SealribbonEvent.Reset)
        assertEquals(SealribbonStage.Empty, h.stage)
        assertFalse(h.state.anchored)
        assertEquals(0L, h.state.drop.hangMs)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(60f))
        h.dispatch(SealribbonEvent.Tick(1000L))
        h.dispatch(SealribbonEvent.Unhang)
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["unhungCount"])
        val emptySnap = SealribbonStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `tick after unhang is noop again`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(60f))
        h.dispatch(SealribbonEvent.Unhang)
        h.dispatch(SealribbonEvent.Tick(500L))
        assertEquals(1, h.stats.noopCount)
        assertEquals(0L, h.state.drop.hangMs)
    }

    @Test
    fun `degraded clamp state survives later tick`() {
        val h = SealribbonHost()
        h.dispatch(SealribbonEvent.Hang(200f))
        h.dispatch(SealribbonEvent.Tick(1000L))
        assertEquals(SealribbonStage.Degraded, h.stage)
    }
}
