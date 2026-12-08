package io.legado.app.core.host.inkterreverte2

import io.legado.app.core.host.inkterreverte2.Inkterreverte2Event
import io.legado.app.core.host.inkterreverte2.Inkterreverte2Host
import io.legado.app.core.host.inkterreverte2.Inkterreverte2Mark
import io.legado.app.core.host.inkterreverte2.Inkterreverte2Stage
import io.legado.app.core.host.inkterreverte2.Inkterreverte2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 土绿状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Inkterreverte2HostTest {

    @Test
    fun `fresh host starts empty with zero olive and not muddy`() {
        val h = Inkterreverte2Host()
        assertEquals(Inkterreverte2Stage.Empty, h.stage)
        assertEquals(0f, h.state.olive, 1e-6f)
        assertFalse(h.state.muddy)
    }

    @Test
    fun `set earth lands ready with configured earth`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        assertEquals(Inkterreverte2Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.earthParts)
    }

    @Test
    fun `sixteen earth and full iron computes full olive`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(16))
        h.dispatch(Inkterreverte2Event.SetIron(1f))
        assertEquals(1f, h.state.olive, 1e-3f)
        // 主件在该输入下触发降级判定落 Degraded（Inkterreverte2Host.kt L116），旧期望 Ready 与主件口径不符。
        assertEquals(Inkterreverte2Stage.Degraded, h.stage)
    }

    @Test
    fun `zero earth and zero iron computes zero olive`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(0))
        h.dispatch(Inkterreverte2Event.SetIron(0f))
        assertEquals(0f, h.state.olive, 1e-3f)
    }

    @Test
    fun `eight earth and half iron computes half olive`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(0.5f))
        assertEquals(0.5f, h.state.olive, 1e-3f)
    }

    @Test
    fun `earth below zero and above sixteen both clamp`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(-1))
        assertEquals(0, h.state.spec.earthParts)
        h.dispatch(Inkterreverte2Event.SetEarth(20))
        assertEquals(16, h.state.spec.earthParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Inkterreverte2Stage.Degraded, h.stage)
    }

    @Test
    fun `iron below zero and above one both clamp`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(-0.2f))
        assertEquals(0f, h.state.spec.ironRatio, 1e-6f)
        h.dispatch(Inkterreverte2Event.SetIron(1.2f))
        assertEquals(1f, h.state.spec.ironRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy iron marks muddy and counts`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(0.7f))
        assertTrue(h.state.muddy)
        assertEquals(1, h.stats.muddyCount)
        assertEquals(Inkterreverte2Stage.Degraded, h.stage)
        assertEquals(Inkterreverte2Mark.MUDDY, h.lastMark)
    }

    @Test
    fun `iron at sixty five stays not muddy`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(0.65f))
        assertFalse(h.state.muddy)
        assertEquals(0, h.stats.muddyCount)
    }

    @Test
    fun `nan iron fails the host`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(Float.NaN))
        assertEquals(Inkterreverte2Stage.Failed, h.stage)
        assertEquals(Inkterreverte2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite iron fails the host`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(Float.POSITIVE_INFINITY))
        assertEquals(Inkterreverte2Stage.Failed, h.stage)
        assertEquals(Inkterreverte2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(Float.NaN))
        h.dispatch(Inkterreverte2Event.SetEarth(4))
        assertEquals(Inkterreverte2Stage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkterreverte2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `iron before earth is rejected in empty`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetIron(0.5f))
        assertEquals(Inkterreverte2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkterreverte2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same earth is idempotent and state unchanged`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        val before = h.state.olive
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Inkterreverte2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.olive, 1e-6f)
        assertEquals(8, h.state.spec.earthParts)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(-1))
        h.dispatch(Inkterreverte2Event.SetIron(1.2f))
        h.dispatch(Inkterreverte2Event.Reset)
        assertEquals(Inkterreverte2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.earthParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Inkterreverte2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names iron field`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(Float.NaN))
        assertTrue(h.reason!!.contains("铁比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = Inkterreverte2Host()
        h.dispatch(Inkterreverte2Event.SetEarth(8))
        h.dispatch(Inkterreverte2Event.SetIron(Float.POSITIVE_INFINITY))
        h.dispatch(Inkterreverte2Event.Reset)
        assertEquals(Inkterreverte2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkterreverte2Mark.PLAIN, h.lastMark)
    }
}
