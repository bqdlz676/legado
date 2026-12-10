package io.legado.app.core.host.inkdragonsblood

import io.legado.app.core.host.inkdragonsblood.InkdragonsbloodEvent
import io.legado.app.core.host.inkdragonsblood.InkdragonsbloodHost
import io.legado.app.core.host.inkdragonsblood.InkdragonsbloodMark
import io.legado.app.core.host.inkdragonsblood.InkdragonsbloodStage
import io.legado.app.core.host.inkdragonsblood.InkdragonsbloodStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 龙血竭状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkdragonsbloodHostTest {

    @Test
    fun `fresh host starts empty with zero spec and clear`() {
        val h = InkdragonsbloodHost()
        assertEquals(InkdragonsbloodStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.resinPurity, 1e-6f)
        assertEquals(0f, h.state.spec.grinding, 1e-6f)
        assertEquals(0f, h.state.crimson, 1e-6f)
        assertFalse(h.state.grainy)
    }

    @Test
    fun `set resin lands ready with configured purity`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(0.7f))
        assertEquals(InkdragonsbloodStage.Ready, h.stage)
        assertEquals(0.7f, h.state.spec.resinPurity, 1e-6f)
    }

    @Test
    fun `set resin and grind computes crimson at midpoint`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(0.5f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(0.5f))
        assertEquals(0.5f, h.state.crimson, 1e-6f)
    }

    @Test
    fun `resin below zero clamps to zero and counts clamped`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(-0.2f))
        assertEquals(0f, h.state.spec.resinPurity, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkdragonsbloodStage.Degraded, h.stage)
        assertEquals(InkdragonsbloodMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `resin above one clamps to one`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(1.4f))
        assertEquals(1f, h.state.spec.resinPurity, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `grind below zero clamps zero and above one clamps one`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(0.7f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(-0.1f))
        assertEquals(0f, h.state.spec.grinding, 1e-6f)
        h.dispatch(InkdragonsbloodEvent.SetGrind(1.8f))
        assertEquals(1f, h.state.spec.grinding, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `coarse grind makes blood grainy and counts grainy`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(0.7f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(0.1f))
        assertTrue(h.state.grainy)
        assertEquals(1, h.stats.grainyCount)
        assertEquals(InkdragonsbloodStage.Degraded, h.stage)
        assertEquals(InkdragonsbloodMark.GRAINY, h.lastMark)
    }

    @Test
    fun `grind at two tenths stays non grainy`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(0.7f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(0.2f))
        assertFalse(h.state.grainy)
        assertEquals(0, h.stats.grainyCount)
    }

    @Test
    fun `crimson spans zero to full across range`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(0f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(0f))
        assertEquals(0f, h.state.crimson, 1e-6f)
        h.dispatch(InkdragonsbloodEvent.SetResin(1f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(1f))
        assertEquals(1f, h.state.crimson, 1e-6f)
    }

    @Test
    fun `grind buffered before resin still reports empty`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetGrind(0.5f))
        assertEquals(InkdragonsbloodStage.Empty, h.stage)
        assertEquals(0.5f, h.state.spec.grinding, 1e-6f)
    }

    @Test
    fun `non finite resin fails the host`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(Float.POSITIVE_INFINITY))
        assertEquals(InkdragonsbloodStage.Failed, h.stage)
        assertEquals(InkdragonsbloodMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `repeating same resin counts idempotent`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(0.7f))
        h.dispatch(InkdragonsbloodEvent.SetResin(0.7f))
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(-0.2f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(0.1f))
        h.dispatch(InkdragonsbloodEvent.Reset)
        assertEquals(InkdragonsbloodStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.resinPurity, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkdragonsbloodStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `boundary purity and grind are not clamped`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(0f))
        h.dispatch(InkdragonsbloodEvent.SetResin(1f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(0f))
        h.dispatch(InkdragonsbloodEvent.SetGrind(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `failed reason names resin field`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(Float.NaN))
        assertTrue(h.reason!!.contains("纯度"))
    }

    @Test
    fun `failed reason names grind field`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetGrind(Float.NaN))
        assertEquals(InkdragonsbloodStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("细度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkdragonsbloodHost()
        h.dispatch(InkdragonsbloodEvent.SetResin(Float.POSITIVE_INFINITY))
        h.dispatch(InkdragonsbloodEvent.Reset)
        assertEquals(InkdragonsbloodStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkdragonsbloodMark.PLAIN, h.lastMark)
    }
}
