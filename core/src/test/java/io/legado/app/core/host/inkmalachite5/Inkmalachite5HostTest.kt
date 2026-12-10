package io.legado.app.core.host.inkmalachite5

import io.legado.app.core.host.inkmalachite5.Inkmalachite5Event
import io.legado.app.core.host.inkmalachite5.Inkmalachite5Host
import io.legado.app.core.host.inkmalachite5.Inkmalachite5Mark
import io.legado.app.core.host.inkmalachite5.Inkmalachite5Stage
import io.legado.app.core.host.inkmalachite5.Inkmalachite5Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石绿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkmalachite5HostTest {

    @Test
    fun `fresh host starts empty with zero verdant and not banded`() {
        val h = Inkmalachite5Host()
        assertEquals(Inkmalachite5Stage.Empty, h.stage)
        assertEquals(0f, h.state.verdant, 1e-6f)
        assertFalse(h.state.banded)
    }

    @Test
    fun `set band lands ready with configured band`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        assertEquals(Inkmalachite5Stage.Ready, h.stage)
        assertEquals(7, h.state.spec.band)
    }

    @Test
    fun `full band and full green compute full verdant`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(14))
        h.dispatch(Inkmalachite5Event.SetGreen(1f))
        assertEquals(1f, h.state.verdant, 1e-6f)
        assertEquals(Inkmalachite5Stage.Degraded, h.stage)
    }

    @Test
    fun `zero band and zero green compute zero verdant`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(0))
        h.dispatch(Inkmalachite5Event.SetGreen(0f))
        assertEquals(0f, h.state.verdant, 1e-6f)
    }

    @Test
    fun `mid band and half green compute half verdant`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        h.dispatch(Inkmalachite5Event.SetGreen(0.5f))
        assertEquals(0.5f, h.state.verdant, 1e-6f)
    }

    @Test
    fun `band below zero and above fourteen both clamp`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(-3))
        assertEquals(0, h.state.spec.band)
        h.dispatch(Inkmalachite5Event.SetBand(18))
        assertEquals(14, h.state.spec.band)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkmalachite5Stage.Degraded, h.stage)
    }

    @Test
    fun `green below zero and above one both clamp`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        h.dispatch(Inkmalachite5Event.SetGreen(-0.2f))
        assertEquals(0f, h.state.spec.greenRatio, 1e-6f)
        h.dispatch(Inkmalachite5Event.SetGreen(1.2f))
        assertEquals(1f, h.state.spec.greenRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `twelve band marks banded and counts`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(12))
        assertTrue(h.state.banded)
        assertEquals(1, h.stats.bandedCount)
        assertEquals(Inkmalachite5Stage.Degraded, h.stage)
        assertEquals(Inkmalachite5Mark.BANDED, h.lastMark)
    }

    @Test
    fun `eleven band stays not banded`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(11))
        assertFalse(h.state.banded)
        assertEquals(0, h.stats.bandedCount)
    }

    @Test
    fun `repeated same band is idempotent and state unchanged`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        val before = h.state.verdant
        h.dispatch(Inkmalachite5Event.SetBand(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkmalachite5Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.verdant, 1e-6f)
        assertEquals(7, h.state.spec.band)
    }

    @Test
    fun `green before band is rejected and stays empty`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetGreen(0.5f))
        assertEquals(Inkmalachite5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkmalachite5Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite NaN green fails the host`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        h.dispatch(Inkmalachite5Event.SetGreen(Float.NaN))
        assertEquals(Inkmalachite5Stage.Failed, h.stage)
        assertEquals(Inkmalachite5Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite infinite green fails the host`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        h.dispatch(Inkmalachite5Event.SetGreen(Float.POSITIVE_INFINITY))
        assertEquals(Inkmalachite5Stage.Failed, h.stage)
        assertEquals(Inkmalachite5Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected, reset keeps stats and snapshot baseline zero`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        h.dispatch(Inkmalachite5Event.SetGreen(Float.NaN))
        h.dispatch(Inkmalachite5Event.SetBand(9))
        assertEquals(Inkmalachite5Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkmalachite5Mark.REJECTED, h.lastMark)
        h.dispatch(Inkmalachite5Event.Reset)
        assertEquals(Inkmalachite5Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        val emptySnap = Inkmalachite5Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names green field`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        h.dispatch(Inkmalachite5Event.SetGreen(Float.NaN))
        assertTrue(h.reason!!.contains("绿比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkmalachite5Host()
        h.dispatch(Inkmalachite5Event.SetBand(7))
        h.dispatch(Inkmalachite5Event.SetGreen(Float.POSITIVE_INFINITY))
        h.dispatch(Inkmalachite5Event.Reset)
        assertEquals(Inkmalachite5Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkmalachite5Mark.PLAIN, h.lastMark)
    }
}
