package io.legado.app.core.host.inkgamboge2

import io.legado.app.core.host.inkgamboge2.Gamboge2Mark
import io.legado.app.core.host.inkgamboge2.Gamboge2Stage
import io.legado.app.core.host.inkgamboge2.Inkgamboge2Event
import io.legado.app.core.host.inkgamboge2.Inkgamboge2Host
import io.legado.app.core.host.inkgamboge2.Inkgamboge2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藤黄墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkgamboge2HostTest {

    @Test
    fun `fresh host starts dry with zero brightness`() {
        val h = Inkgamboge2Host()
        assertEquals(Gamboge2Stage.Dry, h.stage)
        assertEquals(0f, h.state.brightness, 1e-6f)
        assertFalse(h.state.dissolved)
    }

    @Test
    fun `resin below zero clamps to min`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(-0.5f))
        assertEquals(0f, h.state.spec.resinRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `resin above one clamps to max`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(1.4f))
        assertEquals(1f, h.state.spec.resinRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `water below zero clamps to min`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetWater(-0.2f))
        assertEquals(0f, h.state.spec.waterRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `water above one clamps to max`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetWater(1.8f))
        assertEquals(1f, h.state.spec.waterRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `brightness follows resin and water formula`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(0.5f))
        h.dispatch(Inkgamboge2Event.SetWater(0.5f))
        // 0.5×0.55 + 0.5×0.45 = 0.275 + 0.225 = 0.50
        assertEquals(0.5f, h.state.brightness, 1e-6f)
    }

    @Test
    fun `full inputs saturate brightness at one`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(1f))
        h.dispatch(Inkgamboge2Event.SetWater(1f))
        assertEquals(1f, h.state.brightness, 1e-6f)
    }

    @Test
    fun `water above gate dissolves`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetWater(0.7f))
        assertTrue(h.state.dissolved)
    }

    @Test
    fun `water exactly gate does not dissolve`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetWater(0.6f))
        assertFalse(h.state.dissolved)
    }

    @Test
    fun `repeated resin event is idempotent`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(0.5f))
        h.dispatch(Inkgamboge2Event.SetWater(0.5f))
        val before = h.state.brightness
        h.dispatch(Inkgamboge2Event.SetResin(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Gamboge2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.brightness, 1e-6f)
    }

    @Test
    fun `repeated water event is idempotent`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(0.5f))
        h.dispatch(Inkgamboge2Event.SetWater(0.5f))
        h.dispatch(Inkgamboge2Event.SetWater(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.waterRatio, 1e-6f)
    }

    @Test
    fun `dissolve bright high brightness lands bright`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(1f))
        h.dispatch(Inkgamboge2Event.SetWater(0.8f))
        // 1×0.55 + 0.8×0.45 = 0.55 + 0.36 = 0.91
        h.dispatch(Inkgamboge2Event.Dissolve)
        assertEquals(Gamboge2Stage.Bright, h.stage)
        assertEquals(1, h.stats.brightCount)
        assertEquals(Gamboge2Mark.BRIGHT, h.lastMark)
    }

    @Test
    fun `dissolve low brightness lands mixed`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(0.2f))
        h.dispatch(Inkgamboge2Event.SetWater(0.7f))
        // 0.2×0.55 + 0.7×0.45 = 0.11 + 0.315 = 0.425
        h.dispatch(Inkgamboge2Event.Dissolve)
        assertEquals(Gamboge2Stage.Mixed, h.stage)
        assertTrue(h.state.dissolved)
    }

    @Test
    fun `reset lands reset stage but keeps accumulated stats`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(1f))
        h.dispatch(Inkgamboge2Event.SetWater(0.8f))
        h.dispatch(Inkgamboge2Event.Dissolve)
        h.dispatch(Inkgamboge2Event.Reset)
        assertEquals(Gamboge2Stage.Reset, h.stage)
        assertEquals(0f, h.state.brightness, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite resin is rejected and state unchanged`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetResin(Float.NaN))
        assertEquals(Gamboge2Stage.Dry, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Gamboge2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats merge is associative and commutative`() {
        val a = Inkgamboge2Stats.Empty.bump(eventTotal = 2, success = 1)
        val b = Inkgamboge2Stats.Empty.bump(eventTotal = 3, rejected = 1)
        val c = Inkgamboge2Stats.Empty.bump(clamped = 2, idempotent = 1)
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a.merge(b), b.merge(a))
        assertEquals(Inkgamboge2Stats.Empty.merge(a), a)
    }

    @Test
    fun `non finite water is rejected and state unchanged`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetWater(Float.NaN))
        assertEquals(Gamboge2Stage.Dry, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Gamboge2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset after rejected clears mark`() {
        val h = Inkgamboge2Host()
        h.dispatch(Inkgamboge2Event.SetWater(Float.POSITIVE_INFINITY))
        h.dispatch(Inkgamboge2Event.Reset)
        assertEquals(Gamboge2Stage.Reset, h.stage)
        assertEquals(Gamboge2Mark.PLAIN, h.lastMark)
    }
}
