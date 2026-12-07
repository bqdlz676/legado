package io.legado.app.core.host.knotweedweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蓼穗纹压深配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class KnotweedweightHostTest {

    private fun host() = KnotweedweightHost()

    private fun inspect(h: KnotweedweightHost, depth: Int, thickness: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = thickness, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `safe press resolves ready`() {
        val h = host()
        inspect(h, 50, 100)
        assertTrue(h.state.resolved)
        assertEquals(50, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(60, h.state.advisedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("knotweedweight-ready", h.state.messageKey)
        assertEquals("knotweedweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `pierce depth degrades with lift advice`() {
        val h = host()
        inspect(h, 61, 100)
        assertFalse(h.state.resolved)
        assertEquals(39, h.state.reliefHeight)
        assertTrue(h.state.pierce)
        assertEquals(60, h.state.advisedDepth)
        assertEquals(WeightReason.PIERCE, h.state.reason)
        assertEquals("knotweedweight-pierce", h.state.messageKey)
        assertEquals("knotweedweight-advice-lift-depth", h.state.adviceKey)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `depth at three fifths boundary does not pierce`() {
        val h = host()
        inspect(h, 60, 100)
        assertFalse(h.state.pierce)
        assertEquals(40, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth just over three fifths pierces`() {
        val h = host()
        inspect(h, 31, 50)
        assertTrue(h.state.pierce)
        assertEquals(19, h.state.reliefHeight)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `zero depth reports empty key`() {
        val h = host()
        inspect(h, 0, 100)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.NO_PRESS, h.state.reason)
        assertEquals("knotweedweight-no-press", h.state.messageKey)
        assertEquals("knotweedweight-advice-set-depth", h.state.adviceKey)
        assertEquals(100, h.state.reliefHeight)
        assertEquals(60, h.state.advisedDepth)
        assertFalse(h.state.pierce)
        assertEquals(WeightMark.NO_PRESS, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
    }

    @Test
    fun `zero thickness fails with invalid code`() {
        val h = host()
        inspect(h, 10, 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("knotweedweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 100)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 10, -1)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `full depth leaves zero relief and pierces`() {
        val h = host()
        inspect(h, 100, 100)
        assertEquals(0, h.state.reliefHeight)
        assertTrue(h.state.pierce)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 50, 100)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 50, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["pierceCount"])
    }

    @Test
    fun `pierce and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 61, 100)
        inspect(h, 0, 100)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.pierceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 50, 100)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(50, h.state.pressDepth)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `advised depth uses integer division`() {
        val h = host()
        inspect(h, 20, 70)
        assertEquals(42, h.state.advisedDepth)
        assertFalse(h.state.pierce)
        assertEquals(50, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 50, 100)
        inspect(h, 61, 100)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `captured at passes through now ms`() {
        val h = host()
        inspect(h, 50, 100, 1700000000456L)
        assertEquals(1700000000456L, h.state.capturedAt)
    }
}
