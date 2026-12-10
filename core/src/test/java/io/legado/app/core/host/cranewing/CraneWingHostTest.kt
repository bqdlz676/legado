package io.legado.app.core.host.cranewing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鹤翼翼展测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CraneWingHostTest {

    private fun host() = CraneWingHost()

    private fun measure(h: CraneWingHost, span: Int, feathers: Int, nowMs: Long = 0L) {
        h.dispatch(CraneWingEvent.Measure(wingspan = span, featherCount = feathers, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.featherGap)
        assertEquals(0, h.state.coverage)
        assertFalse(h.state.needReduceFeathers)
        assertEquals(CraneWingStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal span and feathers leave ready result`() {
        val h = host()
        measure(h, 100, 4)
        assertEquals(25, h.state.featherGap)
        assertEquals(100, h.state.coverage)
        assertFalse(h.state.needReduceFeathers)
        assertEquals(4, h.state.advisedFeathers)
        assertEquals(CraneWingMark.READY, h.lastMark)
        assertEquals(CraneWingStage.Ready, h.stage)
    }

    @Test
    fun `gap exactly two stays at lower bound ready`() {
        val h = host()
        measure(h, 10, 5)
        assertEquals(2, h.state.featherGap)
        assertEquals(10, h.state.coverage)
        assertFalse(h.state.needReduceFeathers)
        assertEquals(5, h.state.advisedFeathers)
        assertEquals(CraneWingStage.Ready, h.stage)
    }

    @Test
    fun `gap one triggers reduce degraded`() {
        val h = host()
        measure(h, 10, 9)
        assertEquals(1, h.state.featherGap)
        assertEquals(9, h.state.coverage)
        assertTrue(h.state.needReduceFeathers)
        assertEquals(5, h.state.advisedFeathers)
        assertEquals(CraneWingMark.REDUCE, h.lastMark)
        assertEquals("cranewing-reduce-feathers", h.lastHint)
        assertEquals(CraneWingStage.Degraded, h.stage)
    }

    @Test
    fun `odd span keeps integer quotient and remainder`() {
        val h = host()
        measure(h, 101, 3)
        assertEquals(33, h.state.featherGap)
        assertEquals(99, h.state.coverage)
        assertEquals(101, h.state.wingspan)
    }

    @Test
    fun `zero span lands empty with span mark`() {
        val h = host()
        measure(h, 0, 4)
        assertEquals(0, h.state.featherGap)
        assertEquals(CraneWingMark.SPAN_ZERO, h.lastMark)
        assertEquals("cranewing-span-zero", h.lastHint)
        assertEquals(CraneWingStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero feathers lands empty with feather mark`() {
        val h = host()
        measure(h, 100, 0)
        assertEquals(0, h.state.featherGap)
        assertEquals(CraneWingMark.FEATHER_ZERO, h.lastMark)
        assertEquals("cranewing-feather-zero", h.lastHint)
        assertEquals(CraneWingStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative span fails`() {
        val h = host()
        measure(h, -1, 4)
        assertEquals(CraneWingMark.INVALID, h.lastMark)
        assertEquals("cranewing-invalid-input", h.lastHint)
        assertEquals(CraneWingStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative feathers fails`() {
        val h = host()
        measure(h, 100, -1)
        assertEquals(CraneWingStage.Failed, h.stage)
        assertEquals(CraneWingMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reduce counters accumulate across measures`() {
        val h = host()
        measure(h, 10, 9)
        measure(h, 100, 8)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(110, h.stats.spanTotal)
        assertEquals(17, h.stats.featherTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 100, 4)
        h.dispatch(CraneWingEvent.Reset)
        assertEquals(0, h.state.featherGap)
        assertEquals(0, h.state.advisedFeathers)
        assertEquals(CraneWingStage.Empty, h.stage)
        assertEquals(CraneWingMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 100, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(100, snap["spanTotal"])
        assertEquals(4, snap["featherTotal"])
        assertEquals(0, snap["reduceCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 100, 4)
        measure(h, -3, 1)
        assertEquals(25, h.state.featherGap)
        assertEquals(100, h.state.wingspan)
        assertEquals(CraneWingStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 120, 6)
        assertEquals(120, h.state.wingspan)
        assertEquals(6, h.state.featherCount)
        assertEquals(20, h.state.featherGap)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 100, 4)
        measure(h, 100, 8)
        h.dispatch(CraneWingEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `seven span divided by four falls back to reduce`() {
        val h = host()
        measure(h, 7, 4)
        assertEquals(1, h.state.featherGap)
        assertTrue(h.state.needReduceFeathers)
        assertEquals(3, h.state.advisedFeathers)
        assertEquals(CraneWingStage.Degraded, h.stage)
    }
}
