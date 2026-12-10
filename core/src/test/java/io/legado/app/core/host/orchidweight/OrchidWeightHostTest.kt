package io.legado.app.core.host.orchidweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兰叶压深测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class OrchidWeightHostTest {

    private fun host() = OrchidWeightHost()

    private fun measure(h: OrchidWeightHost, depth: Int, thick: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Measure(pressDepth = depth, paperThick = thick, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero counts`() {
        val h = host()
        assertEquals(0, h.state.raisedHeight)
        assertFalse(h.state.pierce)
        assertEquals(0, h.state.advisedDepth)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `shallow press leaves ready result`() {
        val h = host()
        measure(h, 3, 10)
        assertEquals(7, h.state.raisedHeight)
        assertFalse(h.state.pierce)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `deep press pierces degraded`() {
        val h = host()
        measure(h, 7, 10)
        assertEquals(3, h.state.raisedHeight)
        assertTrue(h.state.pierce)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightMark.PIERCE, h.lastMark)
        assertEquals("orchidweight-pierce", h.lastHint)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `boundary equal depth does not pierce`() {
        val h = host()
        measure(h, 6, 10)
        assertEquals(4, h.state.raisedHeight)
        assertFalse(h.state.pierce)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `zero depth lands empty with depth mark`() {
        val h = host()
        measure(h, 0, 10)
        assertEquals(0, h.state.raisedHeight)
        assertEquals(WeightMark.DEPTH_ZERO, h.lastMark)
        assertEquals("orchidweight-depth-zero", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero thick lands empty with thick mark`() {
        val h = host()
        measure(h, 3, 0)
        assertEquals(0, h.state.raisedHeight)
        assertEquals(WeightMark.THICK_ZERO, h.lastMark)
        assertEquals("orchidweight-thick-zero", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative depth fails`() {
        val h = host()
        measure(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("orchidweight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thick fails`() {
        val h = host()
        measure(h, 3, -10)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `thin paper keeps integer pierce limit`() {
        val h = host()
        measure(h, 5, 7)
        assertEquals(2, h.state.raisedHeight)
        assertTrue(h.state.pierce)
        assertEquals(4, h.state.advisedDepth)
        measure(h, 4, 7)
        assertFalse(h.state.pierce)
    }

    @Test
    fun `pierce counters accumulate across measures`() {
        val h = host()
        measure(h, 7, 10)
        measure(h, 3, 10)
        assertEquals(1, h.stats.pierceCount)
        assertEquals(10, h.stats.depthTotal)
        assertEquals(20, h.stats.thickTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 3, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(0, h.state.raisedHeight)
        assertEquals(0, h.state.advisedDepth)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 3, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(3, snap["depthTotal"])
        assertEquals(10, snap["thickTotal"])
        assertEquals(0, snap["pierceCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 3, 10)
        measure(h, -3, 1)
        assertEquals(7, h.state.raisedHeight)
        assertEquals(3, h.state.pressDepth)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 4, 12)
        assertEquals(4, h.state.pressDepth)
        assertEquals(12, h.state.paperThick)
        assertEquals(8, h.state.raisedHeight)
        assertEquals(7, h.state.advisedDepth)
    }

    @Test
    fun `deep press leaves negative raised margin`() {
        val h = host()
        measure(h, 12, 10)
        assertEquals(-2, h.state.raisedHeight)
        assertTrue(h.state.pierce)
        assertEquals(6, h.state.advisedDepth)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 3, 10)
        measure(h, 7, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
