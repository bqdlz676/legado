package io.legado.app.core.host.petalstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花瓣宽幅测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PetalstepHostTest {

    private fun host() = PetalstepHost()

    private fun adjust(h: PetalstepHost, petals: Int, step: Int, edge: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Adjust(petalCount = petals, step = step, edgeWidth = edge, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero width`() {
        val h = host()
        assertEquals(0, h.state.flowerWidth)
        assertEquals(0, h.state.totalWidth)
        assertFalse(h.state.needShrink)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `flower within border keeps original step`() {
        val h = host()
        adjust(h, 6, 4, 40)
        assertEquals(24, h.state.flowerWidth)
        assertEquals(24, h.state.totalWidth)
        assertFalse(h.state.needShrink)
        assertEquals(4, h.state.fitStep)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `flower over border needs shrinking`() {
        val h = host()
        adjust(h, 6, 4, 20)
        assertEquals(24, h.state.totalWidth)
        assertTrue(h.state.needShrink)
        assertEquals(3, h.state.fitStep)
        assertEquals(StepMark.SHRINK, h.lastMark)
        assertEquals("step-shrink-needed", h.lastHint)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `zero petals lands empty with petals mark`() {
        val h = host()
        adjust(h, 0, 4, 20)
        assertEquals(0, h.state.flowerWidth)
        assertEquals(StepMark.PETALS_ZERO, h.lastMark)
        assertEquals("step-no-petals", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero step lands empty with step mark`() {
        val h = host()
        adjust(h, 6, 0, 20)
        assertEquals(0, h.state.flowerWidth)
        assertEquals(StepMark.STEP_ZERO, h.lastMark)
        assertEquals("step-no-step", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative petal count fails`() {
        val h = host()
        adjust(h, -1, 4, 20)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("step-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative edge width fails`() {
        val h = host()
        adjust(h, 6, 4, -2)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative step fails`() {
        val h = host()
        adjust(h, 6, -1, 20)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `equal width does not trigger shrink`() {
        val h = host()
        adjust(h, 3, 5, 15)
        assertEquals(15, h.state.totalWidth)
        assertFalse(h.state.needShrink)
        assertEquals(5, h.state.fitStep)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `shrink divides edge width by petal count`() {
        val h = host()
        adjust(h, 3, 6, 15)
        assertEquals(18, h.state.totalWidth)
        assertTrue(h.state.needShrink)
        assertEquals(5, h.state.fitStep)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        adjust(h, 6, 4, 40)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.state.flowerWidth)
        assertEquals(0, h.state.fitStep)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        adjust(h, 6, 4, 40)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(6, snap["petalTotal"])
        assertEquals(24, snap["widthTotal"])
        assertEquals(0, snap["shrinkCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `shrink counters accumulate across adjusts`() {
        val h = host()
        adjust(h, 6, 4, 20)
        adjust(h, 3, 6, 15)
        assertEquals(2, h.stats.shrinkCount)
        assertEquals(9, h.stats.petalTotal)
        assertEquals(42, h.stats.widthTotal)
    }

    @Test
    fun `failed adjust keeps previous valid result`() {
        val h = host()
        adjust(h, 6, 4, 40)
        adjust(h, -3, 1, 10)
        assertEquals(24, h.state.totalWidth)
        assertEquals(6, h.state.petalCount)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `zero edge width flags shrink with zero fit step`() {
        val h = host()
        adjust(h, 4, 2, 0)
        assertEquals(8, h.state.totalWidth)
        assertTrue(h.state.needShrink)
        assertEquals(0, h.state.fitStep)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `event total counts every dispatched event`() {
        val h = host()
        adjust(h, 6, 4, 40)
        adjust(h, 3, 5, 15)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
