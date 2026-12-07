package io.legado.app.core.host.petalweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瓣面留白测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PetalweightHostTest {

    private fun host() = PetalweightHost()

    private fun measure(h: PetalweightHost, width: Int, stroke: Int, nowMs: Long = 0L) {
        h.dispatch(WeightEvent.Measure(petalWidth = width, strokeWidth = stroke, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero blank`() {
        val h = host()
        assertEquals(0, h.state.blankWidth)
        assertEquals(0, h.state.blankPermille)
        assertFalse(h.state.clogged)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `ample blank leaves original stroke`() {
        val h = host()
        measure(h, 100, 10)
        assertEquals(80, h.state.blankWidth)
        assertEquals(800, h.state.blankPermille)
        assertFalse(h.state.clogged)
        assertEquals(10, h.state.suggestedStroke)
        assertEquals(WeightMark.READY, h.lastMark)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `blank ratio exactly two hundred is not clogged`() {
        val h = host()
        measure(h, 100, 40)
        assertEquals(20, h.state.blankWidth)
        assertEquals(200, h.state.blankPermille)
        assertFalse(h.state.clogged)
        assertEquals(40, h.state.suggestedStroke)
        assertEquals(WeightStage.Ready, h.stage)
    }

    @Test
    fun `thin blank below limit is clogged`() {
        val h = host()
        measure(h, 100, 41)
        assertEquals(18, h.state.blankWidth)
        assertEquals(180, h.state.blankPermille)
        assertTrue(h.state.clogged)
        assertEquals(20, h.state.suggestedStroke)
        assertEquals(WeightMark.CLOGGED, h.lastMark)
        assertEquals("weight-clogged", h.lastHint)
        assertEquals(WeightStage.Degraded, h.stage)
    }

    @Test
    fun `small petal at boundary keeps current stroke`() {
        val h = host()
        measure(h, 30, 12)
        assertEquals(6, h.state.blankWidth)
        assertEquals(200, h.state.blankPermille)
        assertFalse(h.state.clogged)
        assertEquals(12, h.state.suggestedStroke)
    }

    @Test
    fun `small petal below limit suggests slimmer stroke`() {
        val h = host()
        measure(h, 30, 13)
        assertEquals(4, h.state.blankWidth)
        assertEquals(133, h.state.blankPermille)
        assertTrue(h.state.clogged)
        assertEquals(6, h.state.suggestedStroke)
    }

    @Test
    fun `zero petal width lands empty with width mark`() {
        val h = host()
        measure(h, 0, 10)
        assertEquals(0, h.state.blankPermille)
        assertEquals(WeightMark.WIDTH_ZERO, h.lastMark)
        assertEquals("weight-no-petal-width", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero stroke lands empty with stroke mark`() {
        val h = host()
        measure(h, 100, 0)
        assertEquals(0, h.state.blankWidth)
        assertEquals(WeightMark.STROKE_ZERO, h.lastMark)
        assertEquals("weight-no-stroke", h.lastHint)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative petal width fails`() {
        val h = host()
        measure(h, -1, 10)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals("weight-invalid-input", h.lastHint)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative stroke fails`() {
        val h = host()
        measure(h, 100, -1)
        assertEquals(WeightStage.Failed, h.stage)
        assertEquals(WeightMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `oversized stroke clamps blank to zero`() {
        val h = host()
        measure(h, 10, 10)
        assertEquals(0, h.state.blankWidth)
        assertEquals(0, h.state.blankPermille)
        assertTrue(h.state.clogged)
        assertEquals(2, h.state.suggestedStroke)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 100, 10)
        h.dispatch(WeightEvent.Reset)
        assertEquals(0, h.state.blankWidth)
        assertEquals(0, h.state.suggestedStroke)
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(WeightMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 100, 10)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(100, snap["widthTotal"])
        assertEquals(10, snap["strokeTotal"])
        assertEquals(0, snap["cloggedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `clogged counters accumulate across measures`() {
        val h = host()
        measure(h, 100, 41)
        measure(h, 30, 13)
        assertEquals(2, h.stats.cloggedCount)
        assertEquals(130, h.stats.widthTotal)
        assertEquals(54, h.stats.strokeTotal)
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 100, 10)
        measure(h, -3, 1)
        assertEquals(80, h.state.blankWidth)
        assertEquals(100, h.state.petalWidth)
        assertEquals(WeightStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        measure(h, 100, 10)
        measure(h, 30, 12)
        h.dispatch(WeightEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
