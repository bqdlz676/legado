package io.legado.app.core.host.inklampblack2

import io.legado.app.core.host.inklampblack2.Inklampblack2Event
import io.legado.app.core.host.inklampblack2.Inklampblack2Host
import io.legado.app.core.host.inklampblack2.Inklampblack2Mark
import io.legado.app.core.host.inklampblack2.Inklampblack2Stage
import io.legado.app.core.host.inklampblack2.Inklampblack2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 灯黑状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inklampblack2HostTest {

    @Test
    fun `fresh host starts empty with zero density and not brownish`() {
        val h = Inklampblack2Host()
        assertEquals(Inklampblack2Stage.Empty, h.stage)
        assertEquals(0f, h.state.density, 1e-6f)
        assertFalse(h.state.brownish)
    }

    @Test
    fun `set soot lands ready with configured soot`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        assertEquals(Inklampblack2Stage.Ready, h.stage)
        assertEquals(10, h.state.spec.sootParts)
    }

    @Test
    fun `full soot and full oil computes full density`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(20))
        h.dispatch(Inklampblack2Event.SetOil(1f))
        assertEquals(1f, h.state.density, 1e-6f)
        // oil=1 > 0.5 brownish 闸门（判据④）→ Degraded（判据⑥）
        assertEquals(Inklampblack2Stage.Degraded, h.stage)
    }

    @Test
    fun `zero soot and zero oil computes zero density`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(0))
        h.dispatch(Inklampblack2Event.SetOil(0f))
        assertEquals(0f, h.state.density, 1e-6f)
    }

    @Test
    fun `mid values compute half density`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(0.5f))
        assertEquals(0.5f, h.state.density, 1e-6f)
    }

    @Test
    fun `soot below zero and above twenty both clamp`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(-3))
        assertEquals(0, h.state.spec.sootParts)
        h.dispatch(Inklampblack2Event.SetSoot(26))
        assertEquals(20, h.state.spec.sootParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inklampblack2Stage.Degraded, h.stage)
    }

    @Test
    fun `oil below zero and above one both clamp`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(-0.2f))
        assertEquals(0f, h.state.spec.oilRatio, 1e-6f)
        h.dispatch(Inklampblack2Event.SetOil(1.2f))
        assertEquals(1f, h.state.spec.oilRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy oil marks brownish and counts`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(0.6f))
        assertTrue(h.state.brownish)
        assertEquals(1, h.stats.brownishCount)
        assertEquals(Inklampblack2Stage.Degraded, h.stage)
        assertEquals(Inklampblack2Mark.BROWNISH, h.lastMark)
    }

    @Test
    fun `oil at fifty stays not brownish`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(0.5f))
        assertFalse(h.state.brownish)
        assertEquals(0, h.stats.brownishCount)
    }

    @Test
    fun `repeated same soot is idempotent and state unchanged`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        val before = h.state.density
        h.dispatch(Inklampblack2Event.SetSoot(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inklampblack2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.density, 1e-6f)
        assertEquals(10, h.state.spec.sootParts)
    }

    @Test
    fun `repeated same oil is idempotent`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(0.3f))
        h.dispatch(Inklampblack2Event.SetOil(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.3f, h.state.spec.oilRatio, 1e-6f)
    }

    @Test
    fun `nan oil fails the host`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(Float.NaN))
        assertEquals(Inklampblack2Stage.Failed, h.stage)
        assertEquals(Inklampblack2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite oil fails the host`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(Float.POSITIVE_INFINITY))
        assertEquals(Inklampblack2Stage.Failed, h.stage)
        assertEquals(Inklampblack2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(Float.NaN))
        h.dispatch(Inklampblack2Event.SetOil(0.3f))
        assertEquals(Inklampblack2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inklampblack2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `set oil before soot is rejected`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetOil(0.3f))
        assertEquals(Inklampblack2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inklampblack2Mark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.oilRatio, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(-3))
        h.dispatch(Inklampblack2Event.SetOil(1.2f))
        h.dispatch(Inklampblack2Event.Reset)
        assertEquals(Inklampblack2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.sootParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inklampblack2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names oil field`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(Float.NaN))
        assertTrue(h.reason!!.contains("油比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inklampblack2Host()
        h.dispatch(Inklampblack2Event.SetSoot(10))
        h.dispatch(Inklampblack2Event.SetOil(Float.POSITIVE_INFINITY))
        h.dispatch(Inklampblack2Event.Reset)
        assertEquals(Inklampblack2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inklampblack2Mark.PLAIN, h.lastMark)
    }
}
