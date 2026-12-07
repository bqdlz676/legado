package io.legado.app.core.host.cranestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鹤姿立颈测算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CraneStepHostTest {

    private fun host() = CraneStepHost()

    private fun measure(h: CraneStepHost, height: Int, neck: Int, nowMs: Long = 0L) {
        h.dispatch(CraneStepEvent.Measure(stanceHeight = height, neckLength = neck, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero result`() {
        val h = host()
        assertEquals(0, h.state.neckRatioPerMille)
        assertFalse(h.state.tooShort)
        assertEquals(CraneStepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal height and neck leave ready result`() {
        val h = host()
        measure(h, 100, 30)
        assertEquals(300, h.state.neckRatioPerMille)
        assertFalse(h.state.tooShort)
        assertEquals(30, h.state.advisedNeck)
        assertEquals(CraneStepMark.READY, h.lastMark)
        assertEquals(CraneStepStage.Ready, h.stage)
    }

    @Test
    fun `ratio exactly two hundred stays ready`() {
        val h = host()
        measure(h, 5, 1)
        assertEquals(200, h.state.neckRatioPerMille)
        assertFalse(h.state.tooShort)
        assertEquals(1, h.state.advisedNeck)
        assertEquals(CraneStepStage.Ready, h.stage)
    }

    @Test
    fun `ratio below two hundred triggers short degraded`() {
        val h = host()
        measure(h, 100, 15)
        assertEquals(150, h.state.neckRatioPerMille)
        assertTrue(h.state.tooShort)
        assertEquals(20, h.state.advisedNeck)
        assertEquals(CraneStepMark.SHORT, h.lastMark)
        assertEquals("cranestep-neck-short", h.lastHint)
        assertEquals(CraneStepStage.Degraded, h.stage)
    }

    @Test
    fun `short advice rounds up to minimum neck`() {
        val h = host()
        measure(h, 6, 1)
        assertEquals(166, h.state.neckRatioPerMille)
        assertTrue(h.state.tooShort)
        assertEquals(2, h.state.advisedNeck)
    }

    @Test
    fun `zero height lands empty with height mark`() {
        val h = host()
        measure(h, 0, 4)
        assertEquals(0, h.state.neckRatioPerMille)
        assertEquals(CraneStepMark.HEIGHT_ZERO, h.lastMark)
        assertEquals("cranestep-height-zero", h.lastHint)
        assertEquals(CraneStepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero neck lands empty with neck mark`() {
        val h = host()
        measure(h, 100, 0)
        assertEquals(0, h.state.neckRatioPerMille)
        assertEquals(CraneStepMark.NECK_ZERO, h.lastMark)
        assertEquals("cranestep-neck-zero", h.lastHint)
        assertEquals(CraneStepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        measure(h, -1, 4)
        assertEquals(CraneStepMark.INVALID, h.lastMark)
        assertEquals("cranestep-invalid-input", h.lastHint)
        assertEquals(CraneStepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative neck fails`() {
        val h = host()
        measure(h, 100, -1)
        assertEquals(CraneStepStage.Failed, h.stage)
        assertEquals(CraneStepMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `short counters accumulate across measures`() {
        val h = host()
        measure(h, 100, 15)
        measure(h, 100, 30)
        assertEquals(1, h.stats.shortCount)
        assertEquals(200, h.stats.heightTotal)
        assertEquals(45, h.stats.neckTotal)
    }

    @Test
    fun `reset clears result and restores empty`() {
        val h = host()
        measure(h, 100, 30)
        h.dispatch(CraneStepEvent.Reset)
        assertEquals(0, h.state.neckRatioPerMille)
        assertEquals(0, h.state.advisedNeck)
        assertEquals(CraneStepStage.Empty, h.stage)
        assertEquals(CraneStepMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        measure(h, 100, 30)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(100, snap["heightTotal"])
        assertEquals(30, snap["neckTotal"])
        assertEquals(0, snap["shortCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed measure keeps previous valid result`() {
        val h = host()
        measure(h, 100, 30)
        measure(h, -3, 1)
        assertEquals(300, h.state.neckRatioPerMille)
        assertEquals(100, h.state.stanceHeight)
        assertEquals(CraneStepStage.Failed, h.stage)
    }

    @Test
    fun `ready result echoes original inputs`() {
        val h = host()
        measure(h, 120, 36)
        assertEquals(120, h.state.stanceHeight)
        assertEquals(36, h.state.neckLength)
        assertEquals(300, h.state.neckRatioPerMille)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        measure(h, 100, 30)
        measure(h, 100, 15)
        h.dispatch(CraneStepEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `thin neck on tall crane falls back to short advice`() {
        val h = host()
        measure(h, 1000, 1)
        assertEquals(1, h.state.neckRatioPerMille)
        assertTrue(h.state.tooShort)
        assertEquals(200, h.state.advisedNeck)
        assertEquals(CraneStepStage.Degraded, h.stage)
    }
}
