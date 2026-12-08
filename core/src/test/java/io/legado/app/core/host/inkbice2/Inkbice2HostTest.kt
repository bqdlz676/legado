package io.legado.app.core.host.inkbice2

import io.legado.app.core.host.inkbice2.Inkbice2Event
import io.legado.app.core.host.inkbice2.Inkbice2Host
import io.legado.app.core.host.inkbice2.Inkbice2Mark
import io.legado.app.core.host.inkbice2.Inkbice2Stage
import io.legado.app.core.host.inkbice2.Inkbice2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石绿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkbice2HostTest {

    @Test
    fun `fresh host starts empty with zero freshness and not powdery`() {
        val h = Inkbice2Host()
        assertEquals(Inkbice2Stage.Empty, h.stage)
        assertEquals(0f, h.state.freshness, 1e-6f)
        assertFalse(h.state.powdery)
    }

    @Test
    fun `full blue and no white computes full freshness`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(10))
        h.dispatch(Inkbice2Event.SetWhite(0f))
        assertEquals(1f, h.state.freshness, 1e-6f)
        assertEquals(Inkbice2Stage.Ready, h.stage)
    }

    @Test
    fun `no blue and full white computes zero freshness`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(0))
        h.dispatch(Inkbice2Event.SetWhite(1f))
        assertEquals(0f, h.state.freshness, 1e-6f)
    }

    @Test
    fun `mid blue and half white computes half freshness`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(0.5f))
        assertEquals(0.5f, h.state.freshness, 1e-3f)
    }

    @Test
    fun `white eighty marks powdery and counts`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(0.8f))
        assertTrue(h.state.powdery)
        assertEquals(1, h.stats.powderyCount)
        assertEquals(Inkbice2Mark.POWDERY, h.lastMark)
        assertEquals(Inkbice2Stage.Degraded, h.stage)
    }

    @Test
    fun `blue event after powdery does not double count`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(0.8f))
        h.dispatch(Inkbice2Event.SetBlue(3))
        assertEquals(1, h.stats.powderyCount)
    }

    @Test
    fun `white seventy five stays not powdery`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(0.75f))
        assertFalse(h.state.powdery)
        assertEquals(0, h.stats.powderyCount)
    }

    @Test
    fun `blue below zero clamps to zero`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(-3))
        assertEquals(0, h.state.spec.blueParts)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Inkbice2Mark.CLAMPED, h.lastMark)
        assertEquals(Inkbice2Stage.Degraded, h.stage)
    }

    @Test
    fun `blue above ten clamps to ten`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(16))
        assertEquals(10, h.state.spec.blueParts)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `white below zero clamps to zero`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(-0.2f))
        assertEquals(0f, h.state.spec.whiteRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `white above one clamps to one`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(1.4f))
        assertEquals(1f, h.state.spec.whiteRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `setting white before blue stays empty and rejected`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetWhite(0.5f))
        assertEquals(Inkbice2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkbice2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical blue is idempotent`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(0.5f))
        h.dispatch(Inkbice2Event.SetBlue(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkbice2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical white is idempotent`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(0.5f))
        h.dispatch(Inkbice2Event.SetWhite(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkbice2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `nan white enters failed and counts invalid`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(Float.NaN))
        assertEquals(Inkbice2Stage.Failed, h.stage)
        assertEquals(Inkbice2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite white enters failed and counts invalid`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(Float.POSITIVE_INFINITY))
        assertEquals(Inkbice2Stage.Failed, h.stage)
        assertEquals(Inkbice2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(Float.NaN))
        h.dispatch(Inkbice2Event.SetBlue(8))
        assertEquals(Inkbice2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkbice2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(16))
        h.dispatch(Inkbice2Event.SetWhite(1.4f))
        h.dispatch(Inkbice2Event.Reset)
        assertEquals(Inkbice2Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(16))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkbice2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names white field`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(Float.NaN))
        assertTrue(h.reason!!.contains("白比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkbice2Host()
        h.dispatch(Inkbice2Event.SetBlue(5))
        h.dispatch(Inkbice2Event.SetWhite(Float.POSITIVE_INFINITY))
        h.dispatch(Inkbice2Event.Reset)
        assertEquals(Inkbice2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkbice2Mark.PLAIN, h.lastMark)
    }
}
