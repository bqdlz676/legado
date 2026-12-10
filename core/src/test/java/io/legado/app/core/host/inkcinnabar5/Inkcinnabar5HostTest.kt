package io.legado.app.core.host.inkcinnabar5

import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Event
import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Host
import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Mark
import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Stage
import io.legado.app.core.host.inkcinnabar5.Inkcinnabar5Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朱砂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkcinnabar5HostTest {

    @Test
    fun `fresh host starts empty with zero red and not dull`() {
        val h = Inkcinnabar5Host()
        assertEquals(Inkcinnabar5Stage.Empty, h.stage)
        assertEquals(0f, h.state.cinnabarRed, 1e-6f)
        assertFalse(h.state.dull)
    }

    @Test
    fun `set grind lands ready with configured grind`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        assertEquals(Inkcinnabar5Stage.Ready, h.stage)
        assertEquals(10, h.state.spec.grind)
    }

    @Test
    fun `full grind and full ratio computes full red`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(20))
        h.dispatch(Inkcinnabar5Event.SetVermilion(1f))
        assertEquals(1f, h.state.cinnabarRed, 1e-6f)
        assertEquals(Inkcinnabar5Stage.Ready, h.stage)
    }

    @Test
    fun `zero grind and zero ratio computes zero red`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(0))
        h.dispatch(Inkcinnabar5Event.SetVermilion(0f))
        assertEquals(0f, h.state.cinnabarRed, 1e-6f)
    }

    @Test
    fun `mid grind and mid ratio computes half red`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(0.5f))
        assertEquals(0.5f, h.state.cinnabarRed, 1e-6f)
    }

    @Test
    fun `grind below zero and above twenty both clamp`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(-3))
        assertEquals(0, h.state.spec.grind)
        h.dispatch(Inkcinnabar5Event.SetGrind(25))
        assertEquals(20, h.state.spec.grind)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkcinnabar5Stage.Degraded, h.stage)
    }

    @Test
    fun `ratio below zero and above one both clamp`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(-0.2f))
        assertEquals(0f, h.state.spec.vermilionRatio, 1e-6f)
        h.dispatch(Inkcinnabar5Event.SetVermilion(1.2f))
        assertEquals(1f, h.state.spec.vermilionRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `ratio below thirty marks dull and counts`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(0.25f))
        assertTrue(h.state.dull)
        assertEquals(1, h.stats.dullCount)
        assertEquals(Inkcinnabar5Stage.Degraded, h.stage)
        assertEquals(Inkcinnabar5Mark.DULL, h.lastMark)
    }

    @Test
    fun `ratio at thirty stays not dull`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(0.3f))
        assertFalse(h.state.dull)
        assertEquals(0, h.stats.dullCount)
    }

    @Test
    fun `repeated same grind is idempotent and state unchanged`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        val before = h.state.cinnabarRed
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkcinnabar5Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.cinnabarRed, 1e-6f)
        assertEquals(10, h.state.spec.grind)
    }

    @Test
    fun `repeated same ratio is idempotent`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(0.5f))
        h.dispatch(Inkcinnabar5Event.SetVermilion(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.vermilionRatio, 1e-6f)
    }

    @Test
    fun `ratio before grind is rejected and stays empty`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetVermilion(0.5f))
        assertEquals(Inkcinnabar5Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcinnabar5Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite NaN ratio fails the host`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(Float.NaN))
        assertEquals(Inkcinnabar5Stage.Failed, h.stage)
        assertEquals(Inkcinnabar5Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `non finite infinite ratio fails the host`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(Float.POSITIVE_INFINITY))
        assertEquals(Inkcinnabar5Stage.Failed, h.stage)
        assertEquals(Inkcinnabar5Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(Float.NaN))
        h.dispatch(Inkcinnabar5Event.SetGrind(5))
        assertEquals(Inkcinnabar5Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkcinnabar5Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(-3))
        h.dispatch(Inkcinnabar5Event.SetVermilion(1.2f))
        h.dispatch(Inkcinnabar5Event.Reset)
        assertEquals(Inkcinnabar5Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.grind)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(-3))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkcinnabar5Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names ratio field`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(Float.NaN))
        assertTrue(h.reason!!.contains("朱比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkcinnabar5Host()
        h.dispatch(Inkcinnabar5Event.SetGrind(10))
        h.dispatch(Inkcinnabar5Event.SetVermilion(Float.POSITIVE_INFINITY))
        h.dispatch(Inkcinnabar5Event.Reset)
        assertEquals(Inkcinnabar5Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkcinnabar5Mark.PLAIN, h.lastMark)
    }
}
