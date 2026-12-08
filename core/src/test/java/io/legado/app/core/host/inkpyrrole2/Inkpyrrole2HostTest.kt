package io.legado.app.core.host.inkpyrrole2

import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Event
import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Host
import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Mark
import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Stage
import io.legado.app.core.host.inkpyrrole2.Inkpyrrole2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 吡咯红状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkpyrrole2HostTest {

    @Test
    fun `fresh host starts empty with zero density and not salmon`() {
        val h = Inkpyrrole2Host()
        assertEquals(Inkpyrrole2Stage.Empty, h.stage)
        assertEquals(0f, h.state.density, 1e-6f)
        assertFalse(h.state.salmon)
    }

    @Test
    fun `set red lands ready with configured red parts`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        assertEquals(Inkpyrrole2Stage.Ready, h.stage)
        assertEquals(7, h.state.spec.redParts)
    }

    @Test
    fun `full red and full zinc compute full density`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(14))
        h.dispatch(Inkpyrrole2Event.SetZinc(1f))
        assertEquals(1f, h.state.density, 1e-6f)
        assertEquals(Inkpyrrole2Stage.Ready, h.stage)
    }

    @Test
    fun `zero red and zero zinc compute zero density`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(0))
        h.dispatch(Inkpyrrole2Event.SetZinc(0f))
        assertEquals(0f, h.state.density, 1e-6f)
    }

    @Test
    fun `mid red and mid zinc compute half density`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        h.dispatch(Inkpyrrole2Event.SetZinc(0.5f))
        assertEquals(0.5f, h.state.density, 1e-6f)
    }

    @Test
    fun `red below min and above max both clamp`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(-3))
        assertEquals(0, h.state.spec.redParts)
        h.dispatch(Inkpyrrole2Event.SetRed(18))
        assertEquals(14, h.state.spec.redParts)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `zinc below min and above max both clamp`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        h.dispatch(Inkpyrrole2Event.SetZinc(-0.2f))
        assertEquals(0f, h.state.spec.zincRatio, 1e-6f)
        h.dispatch(Inkpyrrole2Event.SetZinc(1.2f))
        assertEquals(1f, h.state.spec.zincRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low zinc marks salmon and counts`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        h.dispatch(Inkpyrrole2Event.SetZinc(0.1f))
        assertTrue(h.state.salmon)
        assertEquals(1, h.stats.salmonCount)
        assertEquals(Inkpyrrole2Stage.Degraded, h.stage)
        assertEquals(Inkpyrrole2Mark.SALMON, h.lastMark)
    }

    @Test
    fun `zinc at fifteen hundredths stays not salmon`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        h.dispatch(Inkpyrrole2Event.SetZinc(0.15f))
        assertFalse(h.state.salmon)
        assertEquals(0, h.stats.salmonCount)
    }

    @Test
    fun `repeated same red is idempotent and state unchanged`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        val before = h.state.density
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkpyrrole2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.density, 1e-6f)
        assertEquals(7, h.state.spec.redParts)
    }

    @Test
    fun `repeated same zinc is idempotent`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        h.dispatch(Inkpyrrole2Event.SetZinc(0.5f))
        h.dispatch(Inkpyrrole2Event.SetZinc(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.zincRatio, 1e-6f)
    }

    @Test
    fun `zinc before red is rejected`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetZinc(0.5f))
        assertEquals(Inkpyrrole2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkpyrrole2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan zinc fails the host`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetZinc(Float.NaN))
        assertEquals(Inkpyrrole2Stage.Failed, h.stage)
        assertEquals(Inkpyrrole2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite zinc fails the host`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetZinc(Float.POSITIVE_INFINITY))
        assertEquals(Inkpyrrole2Stage.Failed, h.stage)
        assertEquals(Inkpyrrole2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetZinc(Float.NaN))
        h.dispatch(Inkpyrrole2Event.SetRed(7))
        assertEquals(Inkpyrrole2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkpyrrole2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetRed(-3))
        h.dispatch(Inkpyrrole2Event.SetZinc(1.2f))
        h.dispatch(Inkpyrrole2Event.Reset)
        assertEquals(Inkpyrrole2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.redParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["clampedCount"])
        val emptySnap = Inkpyrrole2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names zinc field`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetZinc(Float.NaN))
        assertTrue(h.reason!!.contains("锌比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkpyrrole2Host()
        h.dispatch(Inkpyrrole2Event.SetZinc(Float.POSITIVE_INFINITY))
        h.dispatch(Inkpyrrole2Event.Reset)
        assertEquals(Inkpyrrole2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkpyrrole2Mark.PLAIN, h.lastMark)
    }
}
