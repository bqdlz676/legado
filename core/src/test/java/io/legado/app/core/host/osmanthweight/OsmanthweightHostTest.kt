package io.legado.app.core.host.osmanthweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 桂花纹压深配比纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class OsmanthweightHostTest {

    private fun host() = OsmanthweightHost()

    private fun press(h: OsmanthweightHost, pressDepth: Int, paperThickness: Int, nowMs: Long = 0L) {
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
    fun `ready keeps relief height and advised depth`() {
        val h = host()
        press(h, 6, 10)
        assertTrue(h.state.resolved)
        assertEquals(4, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightReason.READY, h.state.reason)
        assertEquals("osmanthweight-ready", h.state.messageKey)
        assertEquals("osmanthweight-advice-none", h.state.adviceKey)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `pierce degrades with lifted depth advice`() {
        val h = host()
        press(h, 7, 10)
        assertFalse(h.state.resolved)
        assertEquals(3, h.state.reliefHeight)
        assertTrue(h.state.pierce)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightReason.PIERCE, h.state.reason)
        assertEquals("osmanthweight-pierce", h.state.messageKey)
        assertEquals("osmanthweight-advice-lift-depth", h.state.adviceKey)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `boundary equal does not pierce`() {
        val h = host()
        press(h, 6, 10)
        assertFalse(h.state.pierce)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `just over threshold pierces`() {
        val h = host()
        press(h, 7, 10)
        assertTrue(h.state.pierce)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `zero press reports empty key`() {
        val h = host()
        press(h, 0, 10)
        assertFalse(h.state.resolved)
        assertEquals(WeightReason.NO_PRESS, h.state.reason)
        assertEquals("osmanthweight-no-press", h.state.messageKey)
        assertEquals("osmanthweight-advice-set-depth", h.state.adviceKey)
        assertEquals(10, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightMark.NO_PRESS, h.lastMark)
        assertEquals(WeightStage.Empty, h.stage)
    }

    @Test
    fun `zero thickness fails invalid`() {
        val h = host()
        press(h, 5, 0)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("osmanthweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        press(h, -1, 10)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        press(h, 5, -1)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `full press relief height falls to zero`() {
        val h = host()
        press(h, 10, 10)
        assertEquals(0, h.state.reliefHeight)
        assertTrue(h.state.pierce)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `advised depth truncates integer division`() {
        val h = host()
        press(h, 2, 7)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(5, h.state.reliefHeight)
        assertFalse(h.state.pierce)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        press(h, 6, 10)
        h.dispatch(WeightEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries ready count only`() {
        val h = host()
        press(h, 6, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["pierceCount"])
    }

    @Test
    fun `pierce and empty counters accumulate across presses`() {
        val h = host()
        press(h, 7, 10)
        press(h, 0, 10)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.pierceCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed press keeps previous valid resolution`() {
        val h = host()
        press(h, 6, 10)
        press(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.pressDepth)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        press(h, 6, 10)
        press(h, 7, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
