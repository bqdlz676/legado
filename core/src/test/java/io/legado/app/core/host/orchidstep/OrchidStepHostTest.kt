package io.legado.app.core.host.orchidstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兰叶弯度出框纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class OrchidStepHostTest {

    private fun host() = OrchidStepHost()

    private fun measure(h: OrchidStepHost, length: Int, bend: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Measure(leafLength = length, bendDeg = bend, pageWidth = width, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero counts`() {
        val h = host()
        assertEquals(0, h.state.tipOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(0, h.state.advisedBend)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal bend stays in frame`() {
        val h = host()
        measure(h, 90, 45, 100)
        assertEquals(45, h.state.tipOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(45, h.state.advisedBend)
        assertEquals(StepMark.READY, h.lastMark)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `steep bend breaches frame`() {
        val h = host()
        measure(h, 90, 90, 100)
        assertEquals(90, h.state.tipOffset)
        assertTrue(h.state.outOfFrame)
        assertEquals(50, h.state.advisedBend)
        assertEquals(StepMark.BREACH, h.lastMark)
        assertEquals("orchidstep-out-of-frame", h.lastHint)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `offset exactly half stays ready`() {
        val h = host()
        measure(h, 100, 45, 100)
        assertEquals(50, h.state.tipOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `zero bend yields zero offset`() {
        val h = host()
        measure(h, 80, 0, 100)
        assertEquals(0, h.state.tipOffset)
        assertFalse(h.state.outOfFrame)
        assertEquals(0, h.state.advisedBend)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `zero length lands empty with length mark`() {
        val h = host()
        measure(h, 0, 45, 100)
        assertEquals(0, h.state.tipOffset)
        assertEquals(StepMark.LENGTH_ZERO, h.lastMark)
        assertEquals("orchidstep-length-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero width lands empty with width mark`() {
        val h = host()
        measure(h, 90, 45, 0)
        assertEquals(0, h.state.tipOffset)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals("orchidstep-width-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative length fails`() {
        val h = host()
        measure(h, -1, 45, 100)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("orchidstep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `bend over ninety fails`() {
        val h = host()
        measure(h, 90, 91, 100)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        measure(h, 90, 45, -10)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `division keeps integer remainder`() {
        val h = host()
        measure(h, 100, 30, 100)
        assertEquals(33, h.state.tipOffset)
        assertFalse(h.state.outOfFrame)
    }

    @Test
    fun `breach counters accumulate across measures`() {
        val h = host()
        measure(h, 90, 90, 100)
        measure(h, 90, 45, 100)
        assertEquals(1, h.stats.breachCount)
        assertEquals(180, h.stats.lengthTotal)
        assertEquals(135, h.stats.bendTotal)
        assertEquals(200, h.stats.widthTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 90, 45, 100)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.state.tipOffset)
        assertEquals(0, h.state.advisedBend)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 90, 45, 100)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(90, snap["lengthTotal"])
        assertEquals(45, snap["bendTotal"])
        assertEquals(100, snap["widthTotal"])
        assertEquals(0, snap["breachCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 90, 45, 100)
        measure(h, -3, 1, 1)
        assertEquals(45, h.state.tipOffset)
        assertEquals(90, h.state.leafLength)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `advised bend computed from half width when breached`() {
        val h = host()
        measure(h, 20, 90, 20)
        assertEquals(20, h.state.tipOffset)
        assertTrue(h.state.outOfFrame)
        assertEquals(45, h.state.advisedBend)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 90, 45, 100)
        measure(h, 100, 45, 100)
        h.dispatch(StepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
