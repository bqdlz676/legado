package io.legado.app.core.host.inkstrontium2

import io.legado.app.core.host.inkstrontium2.Inkstrontium2Event
import io.legado.app.core.host.inkstrontium2.Inkstrontium2Host
import io.legado.app.core.host.inkstrontium2.Inkstrontium2Mark
import io.legado.app.core.host.inkstrontium2.Inkstrontium2Stage
import io.legado.app.core.host.inkstrontium2.Inkstrontium2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 锶黄配色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkstrontium2HostTest {

    @Test
    fun `fresh host starts empty with zero brightness and not chalking`() {
        val h = Inkstrontium2Host()
        assertEquals(Inkstrontium2Stage.Empty, h.stage)
        assertEquals(0f, h.state.brightness, 1e-6f)
        assertFalse(h.state.chalking)
    }

    @Test
    fun `set yellow lands ready with configured yellow parts`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(6))
        assertEquals(Inkstrontium2Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.yellowParts)
    }

    @Test
    fun `full yellow and no varnish computes seven tenths brightness`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(12))
        h.dispatch(Inkstrontium2Event.SetVarnish(0f))
        assertEquals(0.7f, h.state.brightness, 1e-6f)
    }

    @Test
    fun `zero yellow and full varnish computes three tenths brightness`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(0))
        h.dispatch(Inkstrontium2Event.SetVarnish(1f))
        assertEquals(0.3f, h.state.brightness, 1e-6f)
    }

    @Test
    fun `half yellow and half varnish computes half brightness`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(6))
        h.dispatch(Inkstrontium2Event.SetVarnish(0.5f))
        assertEquals(0.5f, h.state.brightness, 1e-4f)
    }

    @Test
    fun `varnish zero point one marks chalking and counts`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(6))
        h.dispatch(Inkstrontium2Event.SetVarnish(0.1f))
        assertTrue(h.state.chalking)
        assertEquals(1, h.stats.chalkingCount)
        assertEquals(Inkstrontium2Mark.CHALKING, h.lastMark)
        assertEquals(Inkstrontium2Stage.Degraded, h.stage)
    }

    @Test
    fun `varnish zero point twelve stays not chalking`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(6))
        h.dispatch(Inkstrontium2Event.SetVarnish(0.12f))
        assertFalse(h.state.chalking)
        assertEquals(0, h.stats.chalkingCount)
    }

    @Test
    fun `yellow below zero and above twelve both clamp`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(-2))
        assertEquals(0, h.state.spec.yellowParts)
        h.dispatch(Inkstrontium2Event.SetYellow(18))
        assertEquals(12, h.state.spec.yellowParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkstrontium2Stage.Degraded, h.stage)
    }

    @Test
    fun `varnish below zero and above one both clamp`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(6))
        h.dispatch(Inkstrontium2Event.SetVarnish(-0.3f))
        assertEquals(0f, h.state.spec.varnishRatio, 1e-6f)
        h.dispatch(Inkstrontium2Event.SetVarnish(1.4f))
        assertEquals(1f, h.state.spec.varnishRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `varnish before yellow is rejected and stays empty`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetVarnish(0.5f))
        assertEquals(Inkstrontium2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkstrontium2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan varnish fails the host and counts invalid`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetVarnish(Float.NaN))
        assertEquals(Inkstrontium2Stage.Failed, h.stage)
        assertEquals(Inkstrontium2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite varnish fails the host and counts invalid`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetVarnish(Float.POSITIVE_INFINITY))
        assertEquals(Inkstrontium2Stage.Failed, h.stage)
        assertEquals(Inkstrontium2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetVarnish(Float.NaN))
        h.dispatch(Inkstrontium2Event.SetYellow(4))
        assertEquals(Inkstrontium2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkstrontium2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same yellow is idempotent and state unchanged`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(6))
        h.dispatch(Inkstrontium2Event.SetVarnish(0.5f))
        val before = h.state.brightness
        h.dispatch(Inkstrontium2Event.SetYellow(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkstrontium2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.brightness, 1e-6f)
        assertEquals(6, h.state.spec.yellowParts)
    }

    @Test
    fun `repeated same varnish is idempotent`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(6))
        h.dispatch(Inkstrontium2Event.SetVarnish(0.5f))
        h.dispatch(Inkstrontium2Event.SetVarnish(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.varnishRatio, 1e-6f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(-2))
        h.dispatch(Inkstrontium2Event.SetVarnish(1.4f))
        h.dispatch(Inkstrontium2Event.Reset)
        assertEquals(Inkstrontium2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.yellowParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetYellow(-2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkstrontium2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names varnish field`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetVarnish(Float.NaN))
        assertTrue(h.reason!!.contains("清漆比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkstrontium2Host()
        h.dispatch(Inkstrontium2Event.SetVarnish(Float.POSITIVE_INFINITY))
        h.dispatch(Inkstrontium2Event.Reset)
        assertEquals(Inkstrontium2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkstrontium2Mark.PLAIN, h.lastMark)
    }
}
