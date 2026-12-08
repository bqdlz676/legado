package io.legado.app.core.host.nibblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔毫兜底纯 JVM 单测：六种边界输入逐条断言归因码、四态与回填值，禁止 null 与异常。
 */
class NibblankHostTest {

    private fun host() = NibblankHost()

    private fun inspect(h: NibblankHost, shaft: Double, diameter: Double, tip: Double, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(shaftLength = shaft, shaftDiameter = diameter, tipLength = tip, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankKind.NORMAL, h.state.kind)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `normal input resolves ready`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        assertTrue(h.state.resolved)
        assertEquals(BlankKind.NORMAL, h.state.kind)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(72.0, h.state.fallbackGrip, 0.0)
        assertEquals(2.5, h.state.fallbackTaper, 0.0)
        assertFalse(h.state.recovered)
    }

    @Test
    fun `empty shaft returns deterministic object`() {
        val h = host()
        inspect(h, 0.0, 10.0, 25.0)
        assertEquals(BlankKind.EMPTY_SHAFT, h.state.kind)
        assertEquals(BlankMark.EMPTY_SHAFT, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.state.reasonCode)
        assertEquals(0.0, h.state.fallbackGrip, 0.0)
        assertEquals(0.0, h.state.fallbackTaper, 0.0)
        assertEquals(0.0, h.state.fallbackCapacity, 0.0)
        assertEquals(1, h.stats.emptyShaftCount)
    }

    @Test
    fun `zero diameter returns deterministic object`() {
        val h = host()
        inspect(h, 180.0, 0.0, 25.0)
        assertEquals(BlankKind.ZERO_DIAMETER, h.state.kind)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.state.reasonCode)
        assertEquals(0.0, h.state.fallbackTaper, 0.0)
        assertEquals(1, h.stats.zeroDiameterCount)
    }

    @Test
    fun `negative tip fails without throwing`() {
        val h = host()
        inspect(h, 180.0, 10.0, -4.0)
        assertEquals(BlankKind.NEGATIVE_TIP, h.state.kind)
        assertEquals(BlankMark.NEGATIVE_TIP, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(3, h.state.reasonCode)
        assertFalse(h.state.recovered)
        assertEquals(1, h.stats.negativeTipCount)
    }

    @Test
    fun `all nan returns deterministic object`() {
        val h = host()
        inspect(h, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, h.state.kind)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(4, h.state.reasonCode)
        assertEquals(0.0, h.state.fallbackGrip, 0.0)
        assertEquals(1, h.stats.allNanCount)
    }

    @Test
    fun `partial nan still returns deterministic object`() {
        val h = host()
        inspect(h, Double.NaN, 10.0, 25.0)
        assertEquals(BlankKind.ALL_NAN, h.state.kind)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(4, h.state.reasonCode)
    }

    @Test
    fun `oversize input degrades and marks recoverable`() {
        val h = host()
        inspect(h, 400.0, 10.0, 25.0)
        assertEquals(BlankKind.OVERSIZE, h.state.kind)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(5, h.state.reasonCode)
        assertTrue(h.state.recovered)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `undersize input degrades and marks recoverable`() {
        val h = host()
        inspect(h, 180.0, 10.0, 1.0)
        assertEquals(BlankKind.UNDERSIZE, h.state.kind)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(6, h.state.reasonCode)
        assertTrue(h.state.recovered)
        assertEquals(1, h.stats.undersizeCount)
    }

    @Test
    fun `lower boundary stays normal`() {
        val h = host()
        inspect(h, 50.0, 4.0, 5.0)
        assertEquals(BlankKind.NORMAL, h.state.kind)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `upper boundary stays normal`() {
        val h = host()
        inspect(h, 300.0, 30.0, 80.0)
        assertEquals(BlankKind.NORMAL, h.state.kind)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `per kind counters accumulate`() {
        val h = host()
        inspect(h, 0.0, 10.0, 25.0)
        inspect(h, 180.0, 0.0, 25.0)
        inspect(h, 180.0, 10.0, -1.0)
        assertEquals(1, h.stats.emptyShaftCount)
        assertEquals(1, h.stats.zeroDiameterCount)
        assertEquals(1, h.stats.negativeTipCount)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `repeat same input yields identical conclusion`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        val first = h.state
        inspect(h, 180.0, 10.0, 25.0)
        assertEquals(first.kind, h.state.kind)
        assertEquals(first.fallbackGrip, h.state.fallbackGrip, 0.0)
        assertEquals(first.fallbackTaper, h.state.fallbackTaper, 0.0)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 0.0, 10.0, 25.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["readyCount"])
        assertEquals(1, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["failedCount"])
        assertEquals(1, snap["emptyShaftCount"])
        assertEquals(11, snap.size)
    }

    @Test
    fun `normal input derives capacity from radius and tip`() {
        val h = host()
        inspect(h, 180.0, 10.0, 25.0)
        val expected = Math.PI / 3.0 * 5.0 * 5.0 * 25.0
        assertEquals(expected, h.state.fallbackCapacity, 0.01)
    }

    @Test
    fun `undersize shaft degrades and empty shaft not recovered`() {
        val h = host()
        inspect(h, 10.0, 10.0, 25.0)
        assertEquals(BlankKind.UNDERSIZE, h.state.kind)
        assertTrue(h.state.recovered)
        val h2 = host()
        inspect(h2, 0.0, 10.0, 25.0)
        assertFalse(h2.state.recovered)
    }
}
