package io.legado.app.core.host.wavecrest

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 峰列装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 夹具波列跨度 1080 像素；波长、振幅、峰数、残留、半波均按整数口径。
 */
class WavecrestHostTest {

    private fun host() = WavecrestHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.wavelength)
        assertEquals(0, h.state.crestCount)
        assertEquals(0, h.state.crestSpacing)
        assertFalse(h.state.needsHalfClip)
        assertEquals(WavecrestStage.Empty, h.stage)
        assertEquals(WavecrestMark.PLAIN, h.lastMark)
    }

    @Test
    fun `exact multiple yields ready face`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(9, h.state.crestCount - 1)
        assertEquals(10, h.state.crestCount)
        assertEquals(120, h.state.crestSpacing)
        assertEquals(0, h.state.remainder)
        assertEquals(60, h.state.halfWave)
        assertFalse(h.state.needsHalfClip)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(WavecrestStage.Ready, h.stage)
    }

    @Test
    fun `remainder above half period needs no clip`() {
        val h = host()
        h.measure(wavelength = 125, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(8, h.state.crestCount - 1)
        assertEquals(80, h.state.remainder)
        assertEquals(62, h.state.halfWave)
        assertFalse(h.state.needsHalfClip)
        assertEquals(WavecrestStage.Ready, h.stage)
    }

    @Test
    fun `remainder below half period needs half clip`() {
        val h = host()
        h.measure(wavelength = 150, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(7, h.state.crestCount - 1)
        assertEquals(30, h.state.remainder)
        assertEquals(75, h.state.halfWave)
        assertTrue(h.state.needsHalfClip)
        assertEquals(WavecrestMark.DEGRADED, h.lastMark)
        assertEquals("half-clip", h.lastHint)
        assertEquals(WavecrestStage.Degraded, h.stage)
    }

    @Test
    fun `odd wavelength half wave floors down`() {
        val h = host()
        h.measure(wavelength = 121, amplitude = 40, span = 1089, nowMs = 0L)
        assertEquals(9, h.state.crestCount - 1)
        assertEquals(0, h.state.remainder)
        assertEquals(60, h.state.halfWave)
    }

    @Test
    fun `coarse train with single crest degrades`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 100, nowMs = 0L)
        assertEquals(1, h.state.crestCount)
        assertEquals(100, h.state.remainder)
        assertEquals(WavecrestMark.DEGRADED, h.lastMark)
        assertEquals("coarse", h.lastHint)
        assertEquals(WavecrestStage.Degraded, h.stage)
    }

    @Test
    fun `zero amplitude flat train degrades`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 0, span = 1080, nowMs = 0L)
        assertEquals(0, h.state.amplitude)
        assertEquals("flat", h.lastHint)
        assertEquals(WavecrestStage.Degraded, h.stage)
    }

    @Test
    fun `wavelength zero fails invalid`() {
        val h = host()
        h.measure(wavelength = 0, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WavecrestMark.INVALID, h.lastMark)
        assertEquals("non-positive-wavelength", h.lastHint)
        assertEquals(WavecrestStage.Failed, h.stage)
    }

    @Test
    fun `negative wavelength fails invalid`() {
        val h = host()
        h.measure(wavelength = -1, amplitude = 40, span = 1080, nowMs = 0L)
        assertEquals(WavecrestStage.Failed, h.stage)
        assertEquals("wavelength must be positive", h.reason)
    }

    @Test
    fun `negative amplitude fails invalid`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = -1, span = 1080, nowMs = 0L)
        assertEquals(WavecrestMark.INVALID, h.lastMark)
        assertEquals("negative-amplitude", h.lastHint)
        assertEquals(WavecrestStage.Failed, h.stage)
    }

    @Test
    fun `zero span fails invalid`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 0, nowMs = 0L)
        assertEquals(WavecrestMark.INVALID, h.lastMark)
        assertEquals("non-positive-span", h.lastHint)
        assertEquals(WavecrestStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = -1L)
        assertEquals(WavecrestMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(WavecrestStage.Failed, h.stage)
    }

    @Test
    fun `remainder equal half wave does not clip`() {
        val h = host()
        h.measure(wavelength = 100, amplitude = 40, span = 150, nowMs = 0L)
        assertEquals(1, h.state.crestCount - 1)
        assertEquals(50, h.state.remainder)
        assertEquals(50, h.state.halfWave)
        assertFalse(h.state.needsHalfClip)
    }

    @Test
    fun `crest count includes origin crest`() {
        val h = host()
        h.measure(wavelength = 200, amplitude = 40, span = 1000, nowMs = 0L)
        assertEquals(5, h.state.crestCount - 1)
        assertEquals(6, h.state.crestCount)
        assertEquals(0, h.state.remainder)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在 dispatch 内 +1（Host.kt:44）；走公开 measure 绕过 dispatch 不计 eventTotal，故改走 Measure 事件。
        h.dispatch(WavecrestEvent.Measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 0L)
        h.dispatch(WavecrestEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals(0, h.state.crestCount)
        assertEquals(WavecrestStage.Empty, h.stage)
        // onReset 仅复位面孔/标记/阶段，累计统计留存不清零；measure 就绪路径 finishedCount=1（Host.kt:101,122-129）。
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `measure event through dispatch`() {
        val h = host()
        h.dispatch(WavecrestEvent.Measure(wavelength = 120, amplitude = 40, span = 1080, nowMs = 12L))
        assertEquals(10, h.state.crestCount)
        assertEquals(WavecrestStage.Ready, h.stage)
        assertEquals(1, h.stats.eventTotal)
    }
}
