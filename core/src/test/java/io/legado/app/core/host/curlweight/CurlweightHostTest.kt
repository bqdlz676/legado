package io.legado.app.core.host.curlweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 螭龙卷身压深配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CurlweightHostTest {

    private fun host() = CurlweightHost()

    private fun inspect(h: CurlweightHost, depth: Int, paper: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Inspect(pressDepth = depth, paperThickness = paper, nowMs = nowMs))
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
    fun `safe depth resolves ready`() {
        val h = host()
        inspect(h, 6, 10)
        assertTrue(h.state.resolved)
        assertFalse(h.state.pierced)
        assertEquals(6, h.state.raisedHeight)
        assertEquals(4, h.state.remainingThickness)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("curlweight-ready", h.state.messageKey)
        assertEquals("curlweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `deep depth pierces`() {
        val h = host()
        inspect(h, 7, 10)
        assertFalse(h.state.resolved)
        assertTrue(h.state.pierced)
        assertEquals(7, h.state.raisedHeight)
        assertEquals(0, h.state.remainingThickness)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightReason.PIERCE, h.state.reason)
        assertEquals("curlweight-pierce", h.state.messageKey)
        assertEquals("curlweight-advice-lift-depth", h.state.adviceKey)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `shallow depth stays ready`() {
        val h = host()
        inspect(h, 3, 10)
        assertEquals(3, h.state.raisedHeight)
        assertEquals(7, h.state.remainingThickness)
        assertEquals(6, h.state.advisedDepth)
        assertFalse(h.state.pierced)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `full depth pierces with no remaining thickness`() {
        val h = host()
        inspect(h, 10, 10)
        assertTrue(h.state.pierced)
        assertEquals(10, h.state.raisedHeight)
        assertEquals(0, h.state.remainingThickness)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `boundary depth five three does not pierce`() {
        val h = host()
        inspect(h, 4, 8)
        assertFalse(h.state.pierced)
        assertEquals(4, h.state.raisedHeight)
        assertEquals(4, h.state.remainingThickness)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth just over boundary pierces`() {
        val h = host()
        inspect(h, 5, 8)
        assertTrue(h.state.pierced)
        assertEquals(5, h.state.raisedHeight)
        assertEquals(0, h.state.remainingThickness)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `zero depth reports empty key`() {
        val h = host()
        inspect(h, 0, 10)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.NO_PRESS, h.state.reason)
        assertEquals("curlweight-no-press", h.state.messageKey)
        assertEquals("curlweight-advice-set-depth", h.state.adviceKey)
        assertEquals(10, h.state.raisedHeight)
        assertEquals(10, h.state.remainingThickness)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightMark.NO_PRESS, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero paper thickness fails`() {
        val h = host()
        inspect(h, 6, 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("curlweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        inspect(h, -1, 10)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative paper thickness fails`() {
        val h = host()
        inspect(h, 6, -1)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 6, 10)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 3, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["pierceCount"])
    }

    @Test
    fun `pierce counters accumulate across inspects`() {
        val h = host()
        inspect(h, 7, 10)
        inspect(h, 5, 8)
        assertEquals(2, h.stats.degradedCount)
        assertEquals(2, h.stats.pierceCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 6, 10)
        inspect(h, -2, 1)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.pressDepth)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 6, 10)
        inspect(h, 7, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
