package io.legado.app.core.host.mallowweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 葵纹压深纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class MallowweightHostTest {

    private fun host() = MallowweightHost()

    private fun inspect(h: MallowweightHost, depth: Int, paper: Int, nowMs: Long = 0L) {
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
        inspect(h, 4, 10)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.reliefHeight)
        assertEquals(6, h.state.advisedDepth)
        assertFalse(h.state.pierce)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("mallowweight-ready", h.state.messageKey)
        assertEquals("mallowweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `deep press pierces and degrades`() {
        val h = host()
        inspect(h, 7, 10)
        assertFalse(h.state.resolved)
        assertEquals(3, h.state.reliefHeight)
        assertEquals(6, h.state.advisedDepth)
        assertTrue(h.state.pierce)
        assertEquals(WeightReason.PIERCE, h.state.reason)
        assertEquals("mallowweight-pierce", h.state.messageKey)
        assertEquals("mallowweight-advice-lift-depth", h.state.adviceKey)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `depth at three fifth boundary does not pierce`() {
        val h = host()
        inspect(h, 6, 10)
        assertEquals(4, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `advised depth truncates integer division`() {
        val h = host()
        inspect(h, 1, 7)
        assertEquals(4, h.state.advisedDepth)
        assertTrue(h.state.resolved)
    }

    @Test
    fun `zero press reports empty`() {
        val h = host()
        inspect(h, 0, 10)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.NO_PRESS, h.state.reason)
        assertEquals("mallowweight-no-press", h.state.messageKey)
        assertEquals("mallowweight-advice-set-depth", h.state.adviceKey)
        assertEquals(10, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(WeightMark.NO_PRESS, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
    }

    @Test
    fun `zero paper thickness fails invalid`() {
        val h = host()
        inspect(h, 4, 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("mallowweight-invalid-input", h.lastHint)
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
    fun `negative paper fails`() {
        val h = host()
        inspect(h, 4, -1)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `relief height zero when depth reaches paper`() {
        val h = host()
        inspect(h, 10, 10)
        assertEquals(0, h.state.reliefHeight)
        assertTrue(h.state.pierce)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `paper nine safe at five and pierce at six`() {
        val h = host()
        inspect(h, 5, 9)
        assertFalse(h.state.pierce)
        assertEquals(WeightStage.Ready, h.stage)
        inspect(h, 6, 9)
        assertTrue(h.state.pierce)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 4, 10)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only ready count`() {
        val h = host()
        inspect(h, 4, 10)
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
        inspect(h, 7, 10)
        inspect(h, 0, 10)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.pierceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 4, 10)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.pressDepth)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 4, 10)
        inspect(h, 7, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
