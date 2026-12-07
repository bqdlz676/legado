package io.legado.app.core.host.lilacweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丁香纹压深配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LilacweightHostTest {

    private fun host() = LilacweightHost()

    private fun inspect(h: LilacweightHost, pressDepth: Int, paperThickness: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = pressDepth, paperThickness = paperThickness, nowMs = nowMs))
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
    fun `depth five on ten ready with relief five`() {
        val h = host()
        inspect(h, 5, 10)
        assertTrue(h.state.resolved)
        assertEquals(5, h.state.pressDepth)
        assertEquals(10, h.state.paperThickness)
        assertEquals(5, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("lilacweight-ready", h.state.messageKey)
        assertEquals("lilacweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
        assertEquals(6, h.state.advisedDepth)
    }

    @Test
    fun `depth seven on ten pierces and degrades`() {
        val h = host()
        inspect(h, 7, 10)
        assertEquals(3, h.state.reliefHeight)
        assertTrue(h.state.pierce)
        assertEquals(WeightReason.PIERCE, h.state.reason)
        assertEquals("lilacweight-pierce", h.state.messageKey)
        assertEquals("lilacweight-advice-lift-depth", h.state.adviceKey)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
        assertEquals(6, h.state.advisedDepth)
    }

    @Test
    fun `boundary equal three fifth does not pierce`() {
        val h = host()
        inspect(h, 6, 10)
        assertFalse(h.state.pierce)
        assertEquals(4, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth equal thickness pierces with zero relief`() {
        val h = host()
        inspect(h, 10, 10)
        assertTrue(h.state.pierce)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `no press reports empty key`() {
        val h = host()
        inspect(h, 0, 10)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.NO_PRESS, h.state.reason)
        assertEquals("lilacweight-no-press", h.state.messageKey)
        assertEquals("lilacweight-advice-set-depth", h.state.adviceKey)
        assertEquals(WeightMark.NO_PRESS, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(10, h.state.reliefHeight)
        assertEquals(6, h.state.advisedDepth)
    }

    @Test
    fun `paper thickness zero fails`() {
        val h = host()
        inspect(h, 5, 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("lilacweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        inspect(h, 5, -2)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `thickness eleven depth six ready`() {
        val h = host()
        inspect(h, 6, 11)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(5, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `thickness fifteen depth nine sits at boundary`() {
        val h = host()
        inspect(h, 9, 15)
        assertEquals(9, h.state.advisedDepth)
        assertEquals(6, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `thickness fifteen depth ten pierces`() {
        val h = host()
        inspect(h, 10, 15)
        assertTrue(h.state.pierce)
        assertEquals(5, h.state.reliefHeight)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 5, 10)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 5, 10)
        inspect(h, 6, 11)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `pierce count accumulates`() {
        val h = host()
        inspect(h, 7, 10)
        inspect(h, 10, 15)
        assertEquals(2, h.stats.pierceCount)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 5, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["pierceCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
    }

    @Test
    fun `ready state keeps input echo`() {
        val h = host()
        inspect(h, 4, 12)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.pressDepth)
        assertEquals(12, h.state.paperThickness)
        assertEquals(8, h.state.reliefHeight)
        assertEquals(WeightStage.Ready, h.stage)
    }
}
