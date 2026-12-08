package io.legado.app.core.host.inkgraphite2

import io.legado.app.core.host.inkgraphite2.Inkgraphite2Event
import io.legado.app.core.host.inkgraphite2.Inkgraphite2Host
import io.legado.app.core.host.inkgraphite2.Inkgraphite2Mark
import io.legado.app.core.host.inkgraphite2.Inkgraphite2Stage
import io.legado.app.core.host.inkgraphite2.Inkgraphite2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石墨灰墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkgraphite2HostTest {

    @Test
    fun `fresh host starts empty with zero sheen and not gritty`() {
        val h = Inkgraphite2Host()
        assertEquals(Inkgraphite2Stage.Empty, h.stage)
        assertEquals(0f, h.state.sheen, 1e-6f)
        assertFalse(h.state.gritty)
    }

    @Test
    fun `full powder and no clay computes full sheen`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(18))
        h.dispatch(Inkgraphite2Event.SetClay(0f))
        assertEquals(1f, h.state.sheen, 1e-6f)
        assertEquals(Inkgraphite2Stage.Ready, h.stage)
    }

    @Test
    fun `no powder and full clay computes zero sheen`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(0))
        h.dispatch(Inkgraphite2Event.SetClay(1f))
        assertEquals(0f, h.state.sheen, 1e-6f)
    }

    @Test
    fun `mid powder and half clay computes half sheen`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(0.5f))
        assertEquals(0.5f, h.state.sheen, 1e-3f)
    }

    @Test
    fun `powder one marks gritty and counts`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(1))
        assertTrue(h.state.gritty)
        assertEquals(1, h.stats.grittyCount)
        assertEquals(Inkgraphite2Mark.GRITTY, h.lastMark)
        assertEquals(Inkgraphite2Stage.Degraded, h.stage)
    }

    @Test
    fun `powder two stays not gritty`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(2))
        assertFalse(h.state.gritty)
        assertEquals(0, h.stats.grittyCount)
    }

    @Test
    fun `powder below zero clamps to zero`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(-3))
        assertEquals(0, h.state.spec.powderParts)
        assertEquals(1, h.stats.clampedCount)
        // 钳到 0 后 powder<2 判 gritty，标记 gritty 优先于 clamped（Host.kt:131-133）→ GRITTY
        assertEquals(Inkgraphite2Mark.GRITTY, h.lastMark)
        assertEquals(Inkgraphite2Stage.Degraded, h.stage)
    }

    @Test
    fun `powder above eighteen clamps to eighteen`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(25))
        assertEquals(18, h.state.spec.powderParts)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `clay below zero clamps to zero`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(-0.2f))
        assertEquals(0f, h.state.spec.clayRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `clay above one clamps to one`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(1.4f))
        assertEquals(1f, h.state.spec.clayRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting clay before powder stays empty and rejected`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetClay(0.5f))
        assertEquals(Inkgraphite2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkgraphite2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical powder is idempotent`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(0.5f))
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkgraphite2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical clay is idempotent`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(0.5f))
        h.dispatch(Inkgraphite2Event.SetClay(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkgraphite2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `nan clay enters failed and counts invalid`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(Float.NaN))
        assertEquals(Inkgraphite2Stage.Failed, h.stage)
        assertEquals(Inkgraphite2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite clay enters failed and counts invalid`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(Float.POSITIVE_INFINITY))
        assertEquals(Inkgraphite2Stage.Failed, h.stage)
        assertEquals(Inkgraphite2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(Float.NaN))
        h.dispatch(Inkgraphite2Event.SetPowder(5))
        assertEquals(Inkgraphite2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkgraphite2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(25))
        h.dispatch(Inkgraphite2Event.SetClay(1.4f))
        h.dispatch(Inkgraphite2Event.Reset)
        assertEquals(Inkgraphite2Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(25))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkgraphite2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names clay field`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(Float.NaN))
        assertTrue(h.reason!!.contains("黏土"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkgraphite2Host()
        h.dispatch(Inkgraphite2Event.SetPowder(9))
        h.dispatch(Inkgraphite2Event.SetClay(Float.POSITIVE_INFINITY))
        h.dispatch(Inkgraphite2Event.Reset)
        assertEquals(Inkgraphite2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkgraphite2Mark.PLAIN, h.lastMark)
    }
}
