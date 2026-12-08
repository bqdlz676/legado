package io.legado.app.core.host.batwing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蝠翼折纹测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BatwingHostTest {

    private fun host() = BatwingHost()

    private fun measure(h: BatwingHost, span: Int, folds: Int, nowMs: Long = 0L) {
        h.dispatch(WingEvent.Measure(wingspan = span, foldCount = folds, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero folds`() {
        val h = host()
        assertEquals(0, h.state.foldLength)
        assertEquals(0, h.state.tipHalfSpan)
        assertFalse(h.state.needReduceFolds)
        assertEquals(WingStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal span and folds leave ready result`() {
        val h = host()
        measure(h, 100, 4)
        assertEquals(25, h.state.foldLength)
        assertEquals(50, h.state.tipHalfSpan)
        assertFalse(h.state.needReduceFolds)
        assertEquals(4, h.state.advisedFolds)
        assertEquals(WingMark.READY, h.lastMark)
        assertEquals(WingStage.Ready, h.stage)
    }

    @Test
    fun `eight folds stay at upper bound ready`() {
        val h = host()
        measure(h, 100, 8)
        assertEquals(12, h.state.foldLength)
        assertEquals(50, h.state.tipHalfSpan)
        assertFalse(h.state.needReduceFolds)
        assertEquals(8, h.state.advisedFolds)
        assertEquals(WingStage.Ready, h.stage)
    }

    @Test
    fun `nine folds trigger reduce degraded`() {
        val h = host()
        measure(h, 100, 9)
        assertEquals(11, h.state.foldLength)
        assertEquals(50, h.state.tipHalfSpan)
        assertTrue(h.state.needReduceFolds)
        assertEquals(8, h.state.advisedFolds)
        assertEquals(WingMark.REDUCE, h.lastMark)
        assertEquals("batwing-reduce-folds", h.lastHint)
        assertEquals(WingStage.Degraded, h.stage)
    }

    @Test
    fun `odd span halves down to integer`() {
        val h = host()
        measure(h, 101, 3)
        assertEquals(33, h.state.foldLength)
        assertEquals(50, h.state.tipHalfSpan)
    }

    @Test
    fun `span one hundred divided by three keeps remainder`() {
        val h = host()
        measure(h, 100, 3)
        assertEquals(33, h.state.foldLength)
        assertEquals(50, h.state.tipHalfSpan)
    }

    @Test
    fun `zero span lands empty with span mark`() {
        val h = host()
        measure(h, 0, 4)
        assertEquals(0, h.state.foldLength)
        assertEquals(WingMark.SPAN_ZERO, h.lastMark)
        assertEquals("batwing-span-zero", h.lastHint)
        assertEquals(WingStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero folds lands empty with fold mark`() {
        val h = host()
        measure(h, 100, 0)
        assertEquals(0, h.state.foldLength)
        assertEquals(50, h.state.tipHalfSpan)
        assertEquals(WingMark.FOLD_ZERO, h.lastMark)
        assertEquals("batwing-fold-zero", h.lastHint)
        assertEquals(WingStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative span fails`() {
        val h = host()
        measure(h, -1, 4)
        assertEquals(WingMark.INVALID, h.lastMark)
        assertEquals("batwing-invalid-input", h.lastHint)
        assertEquals(WingStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative folds fails`() {
        val h = host()
        measure(h, 100, -1)
        assertEquals(WingStage.Failed, h.stage)
        assertEquals(WingMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reduce counters accumulate across measures`() {
        val h = host()
        measure(h, 100, 9)
        measure(h, 100, 8)
        assertEquals(1, h.stats.reduceCount)
        assertEquals(200, h.stats.spanTotal)
        assertEquals(17, h.stats.foldTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 100, 4)
        h.dispatch(WingEvent.Reset)
        assertEquals(0, h.state.foldLength)
        assertEquals(0, h.state.advisedFolds)
        assertEquals(WingStage.Empty, h.stage)
        assertEquals(WingMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 100, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(100, snap["spanTotal"])
        assertEquals(4, snap["foldTotal"])
        assertEquals(0, snap["reduceCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 100, 4)
        measure(h, -3, 1)
        assertEquals(25, h.state.foldLength)
        assertEquals(100, h.state.wingspan)
        assertEquals(WingStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 120, 6)
        assertEquals(120, h.state.wingspan)
        assertEquals(6, h.state.foldCount)
        assertEquals(20, h.state.foldLength)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 100, 4)
        measure(h, 100, 8)
        h.dispatch(WingEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
