package io.legado.app.core.host.inksmaltblue2

import io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Event
import io.legado.app.core.host.inksmaltblue2.InkSmaltblue2Host
import io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Mark
import io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Stage
import io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 钴玻璃蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkSmaltblue2HostTest {

    @Test
    fun `fresh host starts empty with zero vitreous and not gritty`() {
        val h = InkSmaltblue2Host()
        assertEquals(Inksmaltblue2Stage.Empty, h.stage)
        assertEquals(0f, h.state.vitreous, 1e-6f)
        assertFalse(h.state.gritty)
    }

    @Test
    fun `set mill lands ready with configured mill`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        assertEquals(Inksmaltblue2Stage.Ready, h.stage)
        assertEquals(12, h.state.spec.mill)
    }

    @Test
    fun `full mill and full cobalt computes full vitreous`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(24))
        h.dispatch(Inksmaltblue2Event.SetCobalt(1f))
        assertEquals(1f, h.state.vitreous, 1e-6f)
        assertEquals(Inksmaltblue2Stage.Degraded, h.stage)
    }

    @Test
    fun `zero mill and zero cobalt computes zero vitreous`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(0))
        h.dispatch(Inksmaltblue2Event.SetCobalt(0f))
        assertEquals(0f, h.state.vitreous, 1e-6f)
    }

    @Test
    fun `mid values compute half vitreous`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        h.dispatch(Inksmaltblue2Event.SetCobalt(0.5f))
        assertEquals(0.5f, h.state.vitreous, 1e-6f)
    }

    @Test
    fun `mill below zero and above twenty four both clamp`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(-3))
        assertEquals(0, h.state.spec.mill)
        h.dispatch(Inksmaltblue2Event.SetMill(30))
        assertEquals(24, h.state.spec.mill)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inksmaltblue2Stage.Degraded, h.stage)
    }

    @Test
    fun `cobalt below zero and above one both clamp`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        h.dispatch(Inksmaltblue2Event.SetCobalt(-0.2f))
        assertEquals(0f, h.state.spec.cobaltRatio, 1e-6f)
        h.dispatch(Inksmaltblue2Event.SetCobalt(1.2f))
        assertEquals(1f, h.state.spec.cobaltRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `cobalt ninety marks gritty and counts`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        h.dispatch(Inksmaltblue2Event.SetCobalt(0.9f))
        assertTrue(h.state.gritty)
        assertEquals(1, h.stats.grittyCount)
        assertEquals(Inksmaltblue2Stage.Degraded, h.stage)
        assertEquals(Inksmaltblue2Mark.GRITTY, h.lastMark)
    }

    @Test
    fun `cobalt eighty five stays not gritty`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        h.dispatch(Inksmaltblue2Event.SetCobalt(0.85f))
        assertFalse(h.state.gritty)
        assertEquals(0, h.stats.grittyCount)
    }

    @Test
    fun `repeated same mill is idempotent and state unchanged`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        val before = h.state.vitreous
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inksmaltblue2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.vitreous, 1e-6f)
        assertEquals(12, h.state.spec.mill)
    }

    @Test
    fun `repeated same cobalt is idempotent`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        h.dispatch(Inksmaltblue2Event.SetCobalt(0.5f))
        h.dispatch(Inksmaltblue2Event.SetCobalt(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.cobaltRatio, 1e-6f)
    }

    @Test
    fun `cobalt before mill is rejected and stays empty`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetCobalt(0.5f))
        assertEquals(Inksmaltblue2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(Inksmaltblue2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan cobalt fails the host`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        h.dispatch(Inksmaltblue2Event.SetCobalt(Float.NaN))
        assertEquals(Inksmaltblue2Stage.Failed, h.stage)
        assertEquals(Inksmaltblue2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite cobalt fails the host`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetCobalt(Float.POSITIVE_INFINITY))
        assertEquals(Inksmaltblue2Stage.Failed, h.stage)
        assertEquals(Inksmaltblue2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetCobalt(Float.NaN))
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        assertEquals(Inksmaltblue2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inksmaltblue2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(-3))
        h.dispatch(Inksmaltblue2Event.SetCobalt(1.2f))
        h.dispatch(Inksmaltblue2Event.Reset)
        assertEquals(Inksmaltblue2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.mill)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inksmaltblue2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `mill only leaves vitreous zero and gritty false under guard`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(24))
        assertEquals(Inksmaltblue2Stage.Ready, h.stage)
        assertEquals(0f, h.state.vitreous, 1e-6f)
        assertFalse(h.state.gritty)
    }

    @Test
    fun `failed reason names cobalt field`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetMill(12))
        h.dispatch(Inksmaltblue2Event.SetCobalt(Float.NaN))
        assertTrue(h.reason!!.contains("钴比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkSmaltblue2Host()
        h.dispatch(Inksmaltblue2Event.SetCobalt(Float.POSITIVE_INFINITY))
        h.dispatch(Inksmaltblue2Event.Reset)
        assertEquals(Inksmaltblue2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inksmaltblue2Mark.PLAIN, h.lastMark)
    }
}
