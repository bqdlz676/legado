package io.legado.app.core.host.scaledepth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鳞纹压深评估纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ScaledepthHostTest {

    private fun host() = ScaledepthHost()

    private fun measure(h: ScaledepthHost, depth: Int, thick: Int, nowMs: Long = 0L) {
        h.dispatch(DepthEvent.Measure(pressDepth = depth, scaleThickness = thick, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with no measure`() {
        val h = host()
        assertEquals(0, h.state.reliefHeight)
        assertEquals(0, h.state.margin)
        assertFalse(h.state.tooDeep)
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `shallow press sits in safe range`() {
        val h = host()
        measure(h, 20, 40)
        assertEquals(20, h.state.reliefHeight)
        assertEquals(20, h.state.margin)
        assertEquals(50, h.state.percent)
        assertFalse(h.state.tooDeep)
        assertEquals(20, h.state.suggestedDepth)
        assertEquals(DepthMark.READY, h.lastMark)
        assertEquals(DepthStage.Ready, h.stage)
    }

    @Test
    fun `deep press is flagged and degraded`() {
        val h = host()
        measure(h, 35, 40)
        assertEquals(5, h.state.margin)
        assertEquals(87, h.state.percent)
        assertTrue(h.state.tooDeep)
        assertEquals(30, h.state.suggestedDepth)
        assertEquals(DepthMark.TOO_DEEP, h.lastMark)
        assertEquals("depth-too-deep", h.lastHint)
        assertEquals(DepthStage.Degraded, h.stage)
    }

    @Test
    fun `depth exactly three quarters is not too deep`() {
        val h = host()
        measure(h, 30, 40)
        assertFalse(h.state.tooDeep)
        assertEquals(30, h.state.suggestedDepth)
        assertEquals(75, h.state.percent)
        assertEquals(DepthStage.Ready, h.stage)
    }

    @Test
    fun `zero depth lands empty`() {
        val h = host()
        measure(h, 0, 40)
        assertEquals(DepthMark.DEPTH_ZERO, h.lastMark)
        assertEquals("depth-zero", h.lastHint)
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero thickness lands empty`() {
        val h = host()
        measure(h, 20, 0)
        assertEquals(DepthMark.THICK_ZERO, h.lastMark)
        assertEquals("thick-zero", h.lastHint)
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        measure(h, -1, 40)
        assertEquals(DepthMark.INVALID, h.lastMark)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thickness fails`() {
        val h = host()
        measure(h, 20, -2)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(DepthMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `depth through thickness fails with through mark`() {
        val h = host()
        measure(h, 41, 40)
        assertEquals(DepthMark.THROUGH, h.lastMark)
        assertEquals("depth-press-through", h.lastHint)
        assertEquals(DepthStage.Failed, h.stage)
        assertEquals(2, h.reasonCode)
    }

    @Test
    fun `depth equal thickness leaves zero margin but does not through`() {
        val h = host()
        measure(h, 40, 40)
        assertEquals(0, h.state.margin)
        assertEquals(100, h.state.percent)
        assertTrue(h.state.tooDeep)
        assertEquals(30, h.state.suggestedDepth)
        assertEquals(DepthStage.Degraded, h.stage)
    }

    @Test
    fun `small depth reports quarter percent`() {
        val h = host()
        measure(h, 10, 40)
        assertEquals(25, h.state.percent)
        assertEquals(30, h.state.margin)
        assertFalse(h.state.tooDeep)
    }

    @Test
    fun `reset clears measure and restores empty`() {
        val h = host()
        measure(h, 20, 40)
        h.dispatch(DepthEvent.Reset)
        assertEquals(0, h.state.reliefHeight)
        assertEquals(0, h.state.percent)
        assertEquals(DepthStage.Empty, h.stage)
        assertEquals(DepthMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 20, 40)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(20, snap["depthTotal"])
        assertEquals(40, snap["thicknessTotal"])
        assertEquals(0, snap["deepCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 20, 40)
        measure(h, 41, 40)
        assertEquals(20, h.state.pressDepth)
        assertEquals(40, h.state.scaleThickness)
        assertEquals(DepthStage.Failed, h.stage)
    }

    @Test
    fun `suggested depth equals current depth when safe`() {
        val h = host()
        measure(h, 12, 40)
        assertFalse(h.state.tooDeep)
        assertEquals(12, h.state.suggestedDepth)
        assertEquals(28, h.state.margin)
    }
}
