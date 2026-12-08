package io.legado.app.core.host.craneweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鹤纹压印测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CraneWeightHostTest {

    private fun host() = CraneWeightHost()

    private fun measure(h: CraneWeightHost, depth: Int, paper: Int, nowMs: Long = 0L) {
        h.dispatch(CraneWeightEvent.Measure(pressDepth = depth, paperThickness = paper, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.bulgeHeight)
        assertFalse(h.state.punctured)
        assertEquals(CraneWeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal depth and paper leave ready result`() {
        val h = host()
        measure(h, 6, 10)
        assertEquals(4, h.state.bulgeHeight)
        assertFalse(h.state.punctured)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(CraneWeightMark.READY, h.lastMark)
        assertEquals(CraneWeightStage.Ready, h.stage)
    }

    @Test
    fun `depth over three fifths triggers puncture degraded`() {
        val h = host()
        measure(h, 7, 10)
        assertEquals(3, h.state.bulgeHeight)
        assertTrue(h.state.punctured)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(CraneWeightMark.PUNCTURED, h.lastMark)
        assertEquals("craneweight-puncture", h.lastHint)
        assertEquals(CraneWeightStage.Degraded, h.stage)
    }

    @Test
    fun `depth exactly at limit stays ready`() {
        val h = host()
        measure(h, 4, 7)
        assertEquals(3, h.state.bulgeHeight)
        assertFalse(h.state.punctured)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(CraneWeightStage.Ready, h.stage)
    }

    @Test
    fun `seven paper five depth punctures with advice`() {
        val h = host()
        measure(h, 5, 7)
        assertEquals(2, h.state.bulgeHeight)
        assertTrue(h.state.punctured)
        assertEquals(4, h.state.advisedDepth)
        assertEquals(CraneWeightStage.Degraded, h.stage)
    }

    @Test
    fun `zero paper lands empty with paper mark`() {
        val h = host()
        measure(h, 4, 0)
        assertEquals(0, h.state.bulgeHeight)
        assertEquals(CraneWeightMark.PAPER_ZERO, h.lastMark)
        assertEquals("craneweight-paper-zero", h.lastHint)
        assertEquals(CraneWeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero depth lands empty with depth mark`() {
        val h = host()
        measure(h, 0, 10)
        assertEquals(10, h.state.bulgeHeight)
        assertEquals(CraneWeightMark.DEPTH_ZERO, h.lastMark)
        assertEquals("craneweight-depth-zero", h.lastHint)
        assertEquals(CraneWeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        measure(h, -1, 10)
        assertEquals(CraneWeightMark.INVALID, h.lastMark)
        assertEquals("craneweight-invalid-input", h.lastHint)
        assertEquals(CraneWeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative paper fails`() {
        val h = host()
        measure(h, 4, -1)
        assertEquals(CraneWeightStage.Failed, h.stage)
        assertEquals(CraneWeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `puncture counters accumulate across measures`() {
        val h = host()
        measure(h, 7, 10)
        measure(h, 6, 10)
        assertEquals(1, h.stats.punctureCount)
        assertEquals(13, h.stats.depthTotal)
        assertEquals(20, h.stats.paperTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 6, 10)
        h.dispatch(CraneWeightEvent.Reset)
        assertEquals(0, h.state.bulgeHeight)
        assertEquals(0, h.state.advisedDepth)
        assertEquals(CraneWeightStage.Empty, h.stage)
        assertEquals(CraneWeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 6, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(6, snap["depthTotal"])
        assertEquals(10, snap["paperTotal"])
        assertEquals(0, snap["punctureCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 6, 10)
        measure(h, -3, 1)
        assertEquals(4, h.state.bulgeHeight)
        assertEquals(10, h.state.paperThickness)
        assertEquals(CraneWeightStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 6, 12)
        assertEquals(6, h.state.pressDepth)
        assertEquals(12, h.state.paperThickness)
        assertEquals(6, h.state.bulgeHeight)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 6, 10)
        measure(h, 7, 10)
        h.dispatch(CraneWeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `deep press on thin paper leaves negative bulge`() {
        val h = host()
        measure(h, 9, 5)
        assertEquals(-4, h.state.bulgeHeight)
        assertTrue(h.state.punctured)
        assertEquals(3, h.state.advisedDepth)
        assertEquals(CraneWeightStage.Degraded, h.stage)
    }
}
