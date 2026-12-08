package io.legado.app.core.host.grainwave

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 波幅装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 夹具纸面跨度 1080 像素；波长、振幅、单元数、残留、半周期均按整数口径。
 */
class GrainwaveHostTest {

    private fun host() = GrainwaveHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.wavelength)
        assertEquals(0, h.state.peakValleySpacing)
        assertEquals(0, h.state.unitCount)
        assertFalse(h.state.needsHalfCompensation)
        assertEquals(GrainwaveStage.Empty, h.stage)
        assertEquals(GrainwaveMark.PLAIN, h.lastMark)
    }

    @Test
    fun `exact multiple yields ready face`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(9, h.state.unitCount)
        assertEquals(0, h.state.remainder)
        assertEquals(60, h.state.halfPeriod)
        assertEquals(60, h.state.peakValleySpacing)
        assertFalse(h.state.needsHalfCompensation)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(GrainwaveStage.Ready, h.stage)
    }

    @Test
    fun `remainder above half period needs no compensation`() {
        val h = host()
        h.measure(wavelength = 125, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(8, h.state.unitCount)
        assertEquals(80, h.state.remainder)
        assertEquals(62, h.state.halfPeriod)
        assertFalse(h.state.needsHalfCompensation)
        assertEquals(GrainwaveStage.Ready, h.stage)
    }

    @Test
    fun `remainder below half period needs compensation`() {
        val h = host()
        h.measure(wavelength = 150, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(7, h.state.unitCount)
        assertEquals(30, h.state.remainder)
        assertEquals(75, h.state.halfPeriod)
        assertTrue(h.state.needsHalfCompensation)
        assertEquals(GrainwaveMark.DEGRADED, h.lastMark)
        assertEquals(GrainwaveStage.Degraded, h.stage)
    }

    @Test
    fun `odd wavelength spacing floors down`() {
        val h = host()
        h.measure(wavelength = 121, amplitude = 40, span = 1089, nowMs = 0L)
        assertEquals(60, h.state.peakValleySpacing)
        assertEquals(60, h.state.halfPeriod)
    }

    @Test
    fun `coarse texture with single unit degrades`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 100, nowMs = 0L)
        assertEquals(0, h.state.unitCount)
        assertEquals(100, h.state.remainder)
        assertEquals(GrainwaveMark.DEGRADED, h.lastMark)
        assertEquals("coarse", h.lastHint)
        assertEquals(GrainwaveStage.Degraded, h.stage)
    }

    @Test
    fun `zero amplitude flat texture degrades`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 0, span = 1080, nowMs = 0L)
        assertEquals(0, h.state.amplitude)
        assertEquals("flat", h.lastHint)
        assertEquals(GrainwaveStage.Degraded, h.stage)
    }

    @Test
    fun `wavelength zero fails invalid`() {
        val h = host()
        h.measure(wavelength = 0, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(GrainwaveMark.INVALID, h.lastMark)
        assertEquals("non-positive-wavelength", h.lastHint)
        assertEquals(GrainwaveStage.Failed, h.stage)
    }

    @Test
    fun `negative wavelength fails invalid`() {
        val h = host()
        h.measure(wavelength = -1, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(GrainwaveStage.Failed, h.stage)
        assertEquals("wavelength must be positive", h.reason)
    }

    @Test
    fun `negative amplitude fails invalid`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = -1, span = 1080, nowMs = 0L)
        assertEquals(GrainwaveMark.INVALID, h.lastMark)
        assertEquals(GrainwaveStage.Failed, h.stage)
    }

    @Test
    fun `zero span fails invalid`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 0, nowMs = 0L)
        assertEquals(GrainwaveMark.INVALID, h.lastMark)
        assertEquals("non-positive-span", h.lastHint)
        assertEquals(GrainwaveStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = -1L)
        assertEquals(GrainwaveMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(GrainwaveStage.Failed, h.stage)
    }

    @Test
    fun `remainder equal half period does not compensate`() {
        val h = host()
        h.measure(wavelength = 100, amplitude = 40, span = 150, nowMs = 0L)
        assertEquals(1, h.state.unitCount)
        assertEquals(50, h.state.remainder)
        assertEquals(50, h.state.halfPeriod)
        assertFalse(h.state.needsHalfCompensation)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 0L)
        val snap = h.stats.snapshot()
        // eventTotal 只在 dispatch 入口累计；直接调 measure 量取方法、未走 dispatch，故 eventTotal=0
        assertEquals(0, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 0L)
        h.dispatch(GrainwaveEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals(0, h.state.unitCount)
        assertEquals(GrainwaveStage.Empty, h.stage)
        // Reset 只清面孔状态、不清累计统计，finishedCount 保留 measure 成功的 1
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `measure event through dispatch`() {
        val h = host()
        h.dispatch(GrainwaveEvent.Measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 12L))
        assertEquals(9, h.state.unitCount)
        assertEquals(GrainwaveStage.Ready, h.stage)
        assertEquals(1, h.stats.eventTotal)
    }

    @Test
    fun `就绪补偿非法分项计数回查`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 0L)
        h.measure(wavelength = 150, amplitude = 40, span = 1080, nowMs = 0L)
        h.measure(wavelength = 0, amplitude = 40, span = 1080, nowMs = 0L)
        // 直接调 measure 未走 dispatch，eventTotal=0
        assertEquals(0, h.stats.eventTotal)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.invalidCount)
    }

    // 边界 · 整纹单元恰为两个不算粗纹。
    @Test
    fun `unit count exactly two not coarse`() {
        val h = host()
        h.measure(wavelength = 540, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(2, h.state.unitCount)
        assertEquals(0, h.state.remainder)
        assertEquals(GrainwaveStage.Ready, h.stage)
    }
}
