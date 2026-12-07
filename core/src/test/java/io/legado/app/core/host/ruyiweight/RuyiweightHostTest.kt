package io.legado.app.core.host.ruyiweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 如意云头压深配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RuyiweightHostTest {

    private fun host() = RuyiweightHost()

    private fun inspect(h: RuyiweightHost, pressDepth: Int, paperThickness: Int, nowMs: Long = 0L) {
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
    fun `safe depth keeps relief and ready`() {
        val h = host()
        inspect(h, 40, 100)
        assertTrue(h.state.resolved)
        assertFalse(h.state.pierce)
        assertEquals(60, h.state.reliefHeight)
        assertEquals(60, h.state.advisedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("ruyiweight-ready", h.state.messageKey)
        assertEquals("ruyiweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth at three fifth boundary does not pierce`() {
        val h = host()
        inspect(h, 60, 100)
        assertFalse(h.state.pierce)
        assertEquals(40, h.state.reliefHeight)
        assertEquals(60, h.state.advisedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth just over three fifth degrades and flags pierce`() {
        val h = host()
        inspect(h, 61, 100)
        assertFalse(h.state.resolved)
        assertTrue(h.state.pierce)
        assertEquals(39, h.state.reliefHeight)
        assertEquals(60, h.state.advisedDepth)
        assertEquals(WeightReason.PIERCE, h.state.reason)
        assertEquals("ruyiweight-pierce", h.state.messageKey)
        assertEquals("ruyiweight-advice-lift-depth", h.state.adviceKey)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `depth reaching thickness leaves zero relief`() {
        val h = host()
        inspect(h, 100, 100)
        assertEquals(0, h.state.reliefHeight)
        assertTrue(h.state.pierce)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `zero depth reports empty key`() {
        val h = host()
        inspect(h, 0, 100)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.NO_PRESS, h.state.reason)
        assertEquals("ruyiweight-no-press", h.state.messageKey)
        assertEquals("ruyiweight-advice-set-depth", h.state.adviceKey)
        assertEquals(100, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(60, h.state.advisedDepth)
        assertEquals(WeightMark.NO_PRESS, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
    }

    @Test
    fun `zero paper thickness fails with invalid code`() {
        val h = host()
        inspect(h, 40, 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("ruyiweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative press depth fails`() {
        val h = host()
        inspect(h, -1, 100)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative paper thickness fails`() {
        val h = host()
        inspect(h, 40, -1)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `advised depth truncates by integer quotient`() {
        val h = host()
        inspect(h, 4, 9)
        assertEquals(5, h.state.advisedDepth)
        assertEquals(5, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth beyond thickness pierces with zero relief`() {
        val h = host()
        inspect(h, 120, 100)
        assertTrue(h.state.pierce)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 40, 100)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 40, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["pierceCount"])
    }

    @Test
    fun `degraded and empty counters accumulate across inspects`() {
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
        inspect(h, 40, 100)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(100, h.state.paperThickness)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 40, 100)
        inspect(h, 0, 100)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `ready resolution echoes inputs`() {
        val h = host()
        inspect(h, 35, 80)
        assertEquals(35, h.state.pressDepth)
        assertEquals(80, h.state.paperThickness)
        assertEquals(45, h.state.reliefHeight)
        assertEquals(48, h.state.advisedDepth)
        assertFalse(h.state.pierce)
    }
}
