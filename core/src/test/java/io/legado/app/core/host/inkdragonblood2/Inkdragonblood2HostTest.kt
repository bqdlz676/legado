package io.legado.app.core.host.inkdragonblood2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 龙血褐单测：正例（树脂份酒精比齐备落 Ready、深沉度折算）/ 边界（发浑闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设树脂份先报酒精比、NaN / 无穷大落 Failed、空态拒入）三类齐，断言均为具体值。
 */
class Inkdragonblood2HostTest {

    private fun host() = Inkdragonblood2Host()

    @Test
    fun `fresh host starts empty with zero depth`() {
        val h = host()
        assertEquals(Inkdragonblood2Stage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-5f)
        assertFalse(h.state.cloudy)
        assertNull(h.reason)
    }

    @Test
    fun `set resin alone settles ready with configured resin`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        assertEquals(Inkdragonblood2Stage.Ready, h.stage)
        assertEquals(10, h.state.spec.resinParts)
    }

    @Test
    fun `full resin and zero spirit computes resin depth`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(20))
        h.dispatch(Inkdragonblood2Event.SetSpirit(0f))
        assertEquals(0.7f, h.state.depth, 1e-5f)
        assertEquals(Inkdragonblood2Stage.Ready, h.stage)
    }

    @Test
    fun `zero resin and full spirit computes spirit depth`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(0))
        h.dispatch(Inkdragonblood2Event.SetSpirit(1f))
        assertEquals(0.3f, h.state.depth, 1e-5f)
    }

    @Test
    fun `mid values compute half depth`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(0.5f))
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `spirit before resin is rejected and stays empty`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetSpirit(0.3f))
        assertEquals(Inkdragonblood2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkdragonblood2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `resin above max clamps to maximum`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(25))
        assertEquals(20, h.state.spec.resinParts)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `spirit below zero clamps to minimum`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(-0.2f))
        assertEquals(0f, h.state.spec.spiritRatio, 1e-5f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `spirit above one clamps to maximum`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(1.2f))
        assertEquals(1f, h.state.spec.spiritRatio, 1e-5f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `heavy spirit marks cloudy degraded`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(0.9f))
        assertTrue(h.state.cloudy)
        assertEquals(1, h.stats.cloudyCount)
        assertEquals(Inkdragonblood2Stage.Degraded, h.stage)
        assertEquals(Inkdragonblood2Mark.CLOUDY, h.lastMark)
    }

    @Test
    fun `resin event after cloudy does not double count`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(0.9f))
        h.dispatch(Inkdragonblood2Event.SetResin(8))
        assertEquals(1, h.stats.cloudyCount)
    }

    @Test
    fun `spirit at eighty stays not cloudy`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(0.8f))
        assertFalse(h.state.cloudy)
        assertEquals(0, h.stats.cloudyCount)
    }

    @Test
    fun `nan spirit fails the host`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(Float.NaN))
        assertEquals(Inkdragonblood2Stage.Failed, h.stage)
        assertEquals(Inkdragonblood2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite spirit fails the host`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(Float.POSITIVE_INFINITY))
        assertEquals(Inkdragonblood2Stage.Failed, h.stage)
        assertEquals(Inkdragonblood2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(Float.NaN))
        h.dispatch(Inkdragonblood2Event.SetResin(12))
        assertEquals(Inkdragonblood2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkdragonblood2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same resin is idempotent`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(0.5f))
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `repeated same spirit is idempotent`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(0.5f))
        h.dispatch(Inkdragonblood2Event.SetSpirit(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.spiritRatio, 1e-5f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(25))
        h.dispatch(Inkdragonblood2Event.SetSpirit(1.2f))
        h.dispatch(Inkdragonblood2Event.Reset)
        assertEquals(Inkdragonblood2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.resinParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(25))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkdragonblood2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names spirit field`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(Float.NaN))
        assertTrue(h.reason!!.contains("酒精"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(Inkdragonblood2Event.SetResin(10))
        h.dispatch(Inkdragonblood2Event.SetSpirit(Float.POSITIVE_INFINITY))
        h.dispatch(Inkdragonblood2Event.Reset)
        assertEquals(Inkdragonblood2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkdragonblood2Mark.PLAIN, h.lastMark)
    }
}
