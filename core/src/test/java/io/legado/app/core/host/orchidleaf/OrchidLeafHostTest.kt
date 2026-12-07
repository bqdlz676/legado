package io.legado.app.core.host.orchidleaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兰叶排布测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class OrchidLeafHostTest {

    private fun host() = OrchidLeafHost()

    private fun measure(h: OrchidLeafHost, leaves: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(LeafEvent.Measure(leafCount = leaves, pageWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero counts`() {
        val h = host()
        assertEquals(0, h.state.leafWidth)
        assertEquals(0, h.state.spacing)
        assertFalse(h.state.needTrim)
        assertEquals(0, h.state.advisedLeaves)
        assertEquals(LeafStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal leaves and width leave ready result`() {
        val h = host()
        measure(h, 4, 100)
        assertEquals(25, h.state.leafWidth)
        assertEquals(12, h.state.spacing)
        assertFalse(h.state.needTrim)
        assertEquals(4, h.state.advisedLeaves)
        assertEquals(LeafMark.READY, h.lastMark)
        assertEquals(LeafStage.Ready, h.stage)
    }

    @Test
    fun `many leaves trigger trim degraded`() {
        val h = host()
        measure(h, 40, 100)
        assertEquals(2, h.state.leafWidth)
        assertEquals(1, h.state.spacing)
        assertTrue(h.state.needTrim)
        assertEquals(33, h.state.advisedLeaves)
        assertEquals(LeafMark.TRIM, h.lastMark)
        assertEquals("orchidleaf-needs-trim", h.lastHint)
        assertEquals(LeafStage.Degraded, h.stage)
    }

    @Test
    fun `spacing exactly three stays ready`() {
        val h = host()
        measure(h, 10, 60)
        assertEquals(6, h.state.leafWidth)
        assertEquals(3, h.state.spacing)
        assertFalse(h.state.needTrim)
        assertEquals(10, h.state.advisedLeaves)
        assertEquals(LeafStage.Ready, h.stage)
    }

    @Test
    fun `spacing two counts as trim`() {
        val h = host()
        measure(h, 25, 100)
        assertEquals(4, h.state.leafWidth)
        assertEquals(2, h.state.spacing)
        assertTrue(h.state.needTrim)
        assertEquals(33, h.state.advisedLeaves)
    }

    @Test
    fun `zero leaves lands empty with leaf mark`() {
        val h = host()
        measure(h, 0, 100)
        assertEquals(0, h.state.leafWidth)
        assertEquals(0, h.state.spacing)
        assertEquals(LeafMark.LEAF_ZERO, h.lastMark)
        assertEquals("orchidleaf-leaf-zero", h.lastHint)
        assertEquals(LeafStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero width lands empty with width mark`() {
        val h = host()
        measure(h, 4, 0)
        assertEquals(0, h.state.leafWidth)
        assertEquals(LeafMark.WIDTH_ZERO, h.lastMark)
        assertEquals("orchidleaf-width-zero", h.lastHint)
        assertEquals(LeafStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative leaves fails`() {
        val h = host()
        measure(h, -1, 100)
        assertEquals(LeafMark.INVALID, h.lastMark)
        assertEquals("orchidleaf-invalid-input", h.lastHint)
        assertEquals(LeafStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        measure(h, 4, -10)
        assertEquals(LeafStage.Failed, h.stage)
        assertEquals(LeafMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `division keeps integer remainder`() {
        val h = host()
        measure(h, 3, 100)
        assertEquals(33, h.state.leafWidth)
        assertEquals(16, h.state.spacing)
        assertFalse(h.state.needTrim)
    }

    @Test
    fun `trim counters accumulate across measures`() {
        val h = host()
        measure(h, 40, 100)
        measure(h, 4, 100)
        assertEquals(1, h.stats.trimCount)
        assertEquals(44, h.stats.leafTotal)
        assertEquals(200, h.stats.widthTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 4, 100)
        h.dispatch(LeafEvent.Reset)
        assertEquals(0, h.state.leafWidth)
        assertEquals(0, h.state.advisedLeaves)
        assertEquals(LeafStage.Empty, h.stage)
        assertEquals(LeafMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 4, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(4, snap["leafTotal"])
        assertEquals(100, snap["widthTotal"])
        assertEquals(0, snap["trimCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 4, 100)
        measure(h, -3, 1)
        assertEquals(25, h.state.leafWidth)
        assertEquals(4, h.state.leafCount)
        assertEquals(LeafStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 6, 120)
        assertEquals(6, h.state.leafCount)
        assertEquals(120, h.state.pageWidth)
        assertEquals(20, h.state.leafWidth)
        assertEquals(10, h.state.spacing)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 4, 100)
        measure(h, 10, 60)
        h.dispatch(LeafEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `narrow width trim clamps advised leaves to floor`() {
        val h = host()
        measure(h, 4, 5)
        assertEquals(1, h.state.leafWidth)
        assertEquals(0, h.state.spacing)
        assertTrue(h.state.needTrim)
        assertEquals(1, h.state.advisedLeaves)
        assertEquals(LeafStage.Degraded, h.stage)
    }
}
