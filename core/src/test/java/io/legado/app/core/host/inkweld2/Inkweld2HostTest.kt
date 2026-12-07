package io.legado.app.core.host.inkweld2

import io.legado.app.core.host.inkweld2.Inkweld2Event
import io.legado.app.core.host.inkweld2.Inkweld2Host
import io.legado.app.core.host.inkweld2.Inkweld2Mark
import io.legado.app.core.host.inkweld2.Inkweld2Stage
import io.legado.app.core.host.inkweld2.Inkweld2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 焊色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkweld2HostTest {

    @Test
    fun `fresh host starts empty with zero body and not gummy`() {
        val h = Inkweld2Host()
        assertEquals(Inkweld2Stage.Empty, h.stage)
        assertEquals(0f, h.state.body, 1e-6f)
        assertFalse(h.state.gummy)
    }

    @Test
    fun `set ochre lands ready with configured ochre`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(8))
        assertEquals(Inkweld2Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.ochreParts)
    }

    @Test
    fun `full ochre and no oil computes ochre body`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(16))
        h.dispatch(Inkweld2Event.SetOil(0f))
        assertEquals(0.6f, h.state.body, 1e-6f)
    }

    @Test
    fun `zero ochre and full oil computes oil body`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(0))
        h.dispatch(Inkweld2Event.SetOil(1f))
        assertEquals(0.4f, h.state.body, 1e-6f)
    }

    @Test
    fun `mid ochre and half oil computes half body`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(8))
        h.dispatch(Inkweld2Event.SetOil(0.5f))
        assertEquals(0.5f, h.state.body, 1e-4f)
    }

    @Test
    fun `oil above eighty five marks gummy and counts`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(8))
        h.dispatch(Inkweld2Event.SetOil(0.9f))
        assertTrue(h.state.gummy)
        assertEquals(1, h.stats.gummyCount)
        assertEquals(Inkweld2Mark.GUMMY, h.lastMark)
        assertEquals(Inkweld2Stage.Degraded, h.stage)
    }

    @Test
    fun `oil at eighty five stays not gummy`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(8))
        h.dispatch(Inkweld2Event.SetOil(0.85f))
        assertFalse(h.state.gummy)
        assertEquals(0, h.stats.gummyCount)
    }

    @Test
    fun `ochre below zero and above sixteen both clamp`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(-3))
        assertEquals(0, h.state.spec.ochreParts)
        h.dispatch(Inkweld2Event.SetOchre(20))
        assertEquals(16, h.state.spec.ochreParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkweld2Stage.Degraded, h.stage)
    }

    @Test
    fun `oil below zero and above one both clamp`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(8))
        h.dispatch(Inkweld2Event.SetOil(-0.2f))
        assertEquals(0f, h.state.spec.oilRatio, 1e-6f)
        h.dispatch(Inkweld2Event.SetOil(1.3f))
        assertEquals(1f, h.state.spec.oilRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `oil before ochre is rejected and stays empty`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOil(0.3f))
        assertEquals(Inkweld2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkweld2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same ochre is idempotent and state unchanged`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(8))
        val before = h.state.body
        h.dispatch(Inkweld2Event.SetOchre(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkweld2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.body, 1e-6f)
        assertEquals(8, h.state.spec.ochreParts)
    }

    @Test
    fun `repeated same oil is idempotent`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(8))
        h.dispatch(Inkweld2Event.SetOil(0.3f))
        h.dispatch(Inkweld2Event.SetOil(0.3f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.3f, h.state.spec.oilRatio, 1e-6f)
    }

    @Test
    fun `non finite nan oil fails the host`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOil(Float.NaN))
        assertEquals(Inkweld2Stage.Failed, h.stage)
        assertEquals(Inkweld2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite infinite oil fails the host`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOil(Float.POSITIVE_INFINITY))
        assertEquals(Inkweld2Stage.Failed, h.stage)
        assertEquals(Inkweld2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOil(Float.NaN))
        h.dispatch(Inkweld2Event.SetOchre(8))
        assertEquals(Inkweld2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkweld2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(-3))
        h.dispatch(Inkweld2Event.SetOil(1.3f))
        h.dispatch(Inkweld2Event.Reset)
        assertEquals(Inkweld2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.ochreParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkweld2Host()
        h.dispatch(Inkweld2Event.SetOchre(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkweld2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
