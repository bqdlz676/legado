package io.legado.app.core.host.butterweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压印深度测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ButterweightHostTest {

    private fun host() = ButterweightHost()

    private fun measure(h: ButterweightHost, depth: Int, thick: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Measure(pressDepth = depth, paperThickness = thick, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero depth`() {
        val h = host()
        assertEquals(0, h.state.reliefHeight)
        assertFalse(h.state.pressedThrough)
        assertEquals(0, h.state.advisedDepth)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `shallow press leaves ready relief result`() {
        val h = host()
        measure(h, 2, 10)
        assertEquals(8, h.state.reliefHeight)
        assertFalse(h.state.pressedThrough)
        assertEquals(2, h.state.advisedDepth)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth equal three fifths stays ready`() {
        val h = host()
        measure(h, 6, 10)
        assertEquals(4, h.state.reliefHeight)
        assertFalse(h.state.pressedThrough)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `depth above three fifths triggers through degraded`() {
        val h = host()
        measure(h, 7, 10)
        assertEquals(3, h.state.reliefHeight)
        assertTrue(h.state.pressedThrough)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightMark.THROUGH, h.lastMark)
        assertEquals("butterweight-pressed-through", h.lastHint)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `depth beyond thickness fails over press`() {
        val h = host()
        measure(h, 11, 10)
        assertEquals(WeightMark.OVER_PRESS, h.lastMark)
        assertEquals("butterweight-over-press", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        measure(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("butterweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        measure(h, 2, -5)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero thickness lands empty with thick mark`() {
        val h = host()
        measure(h, 2, 0)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(WeightMark.THICK_ZERO, h.lastMark)
        assertEquals("butterweight-thick-zero", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `relief height is thickness minus depth`() {
        val h = host()
        measure(h, 5, 15)
        assertEquals(10, h.state.reliefHeight)
        assertFalse(h.state.pressedThrough)
    }

    @Test
    fun `through counters accumulate across measures`() {
        val h = host()
        measure(h, 7, 10)
        measure(h, 2, 10)
        assertEquals(1, h.stats.throughCount)
        assertEquals(9, h.stats.depthTotal)
        assertEquals(20, h.stats.thickTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 2, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(0, h.state.advisedDepth)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 2, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(2, snap["depthTotal"])
        assertEquals(10, snap["thickTotal"])
        assertEquals(0, snap["throughCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 2, 10)
        measure(h, 11, 10)
        assertEquals(8, h.state.reliefHeight)
        assertEquals(2, h.state.pressDepth)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 3, 15)
        assertEquals(3, h.state.pressDepth)
        assertEquals(15, h.state.paperThickness)
        assertEquals(12, h.state.reliefHeight)
    }

    @Test
    fun `odd thickness threshold rounds down and advised follows`() {
        val h = host()
        measure(h, 5, 7)
        assertTrue(h.state.pressedThrough)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(2, h.state.reliefHeight)
    }

    @Test
    fun `odd thickness shallow side stays ready`() {
        val h = host()
        measure(h, 3, 7)
        assertFalse(h.state.pressedThrough)
        assertEquals(4, h.state.reliefHeight)
        assertEquals(3, h.state.advisedDepth)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 2, 10)
        measure(h, 7, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
