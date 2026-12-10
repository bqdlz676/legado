package io.legado.app.core.host.wavefreq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 道数排布单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 夹具版心宽 1080 像素；道数、残留、居中偏移、总占宽均按整数口径。
 */
class WavefreqHostTest {

    private fun host() = WavefreqHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.pageWidth)
        assertEquals(0, h.state.trackCount)
        assertEquals(0, h.state.centeredOffset)
        assertFalse(h.state.needsCentering)
        assertEquals(WavefreqStage.Empty, h.stage)
        assertEquals(WavefreqMark.PLAIN, h.lastMark)
    }

    @Test
    fun `exact fit needs no centering`() {
        val h = host()
        h.compass(pageWidth = 1080, wavelength = 120, nowMs = 0L)
        assertEquals(9, h.state.trackCount)
        assertEquals(0, h.state.remainder)
        assertEquals(0, h.state.centeredOffset)
        assertEquals(1080, h.state.totalWidth)
        assertFalse(h.state.needsCentering)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(WavefreqStage.Ready, h.stage)
    }

    @Test
    fun `remainder splits into centered offset`() {
        val h = host()
        h.compass(pageWidth = 1080, wavelength = 150, nowMs = 0L)
        assertEquals(7, h.state.trackCount)
        assertEquals(30, h.state.remainder)
        assertEquals(15, h.state.centeredOffset)
        assertEquals(1050, h.state.totalWidth)
        assertTrue(h.state.needsCentering)
    }

    @Test
    fun `odd remainder floors offset down`() {
        val h = host()
        h.compass(pageWidth = 1081, wavelength = 150, nowMs = 0L)
        assertEquals(7, h.state.trackCount)
        assertEquals(31, h.state.remainder)
        assertEquals(15, h.state.centeredOffset)
        assertEquals(1050, h.state.totalWidth)
        assertTrue(h.state.needsCentering)
    }

    @Test
    fun `coarse single track degrades`() {
        val h = host()
        h.compass(pageWidth = 100, wavelength = 120, nowMs = 0L)
        assertEquals(0, h.state.trackCount)
        assertEquals(100, h.state.remainder)
        assertEquals(WavefreqMark.DEGRADED, h.lastMark)
        assertEquals("coarse", h.lastHint)
        assertEquals(WavefreqStage.Degraded, h.stage)
    }

    @Test
    fun `two tracks at boundary are ready`() {
        val h = host()
        h.compass(pageWidth = 240, wavelength = 120, nowMs = 0L)
        assertEquals(2, h.state.trackCount)
        assertEquals(0, h.state.remainder)
        assertEquals(WavefreqStage.Ready, h.stage)
    }

    @Test
    fun `zero page width fails invalid`() {
        val h = host()
        h.compass(pageWidth = 0, wavelength = 120, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WavefreqMark.INVALID, h.lastMark)
        assertEquals("non-positive-pagewidth", h.lastHint)
        assertEquals(WavefreqStage.Failed, h.stage)
    }

    @Test
    fun `negative page width fails invalid`() {
        val h = host()
        h.compass(pageWidth = -1, wavelength = 120, nowMs = 0L)
        assertEquals(WavefreqStage.Failed, h.stage)
        assertEquals("page width must be positive", h.reason)
    }

    @Test
    fun `zero wavelength fails invalid`() {
        val h = host()
        h.compass(pageWidth = 1080, wavelength = 0, nowMs = 0L)
        assertEquals(WavefreqMark.INVALID, h.lastMark)
        assertEquals("non-positive-wavelength", h.lastHint)
        assertEquals(WavefreqStage.Failed, h.stage)
    }

    @Test
    fun `negative wavelength fails invalid`() {
        val h = host()
        h.compass(pageWidth = 1080, wavelength = -1, nowMs = 0L)
        assertEquals(WavefreqStage.Failed, h.stage)
        assertEquals("wavelength must be positive", h.reason)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.compass(pageWidth = 1080, wavelength = 120, nowMs = -1L)
        assertEquals(WavefreqMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(WavefreqStage.Failed, h.stage)
    }

    @Test
    fun `one pixel remainder offsets zero`() {
        val h = host()
        h.compass(pageWidth = 121, wavelength = 120, nowMs = 0L)
        assertEquals(1, h.state.trackCount)
        assertEquals(1, h.state.remainder)
        assertEquals(0, h.state.centeredOffset)
        assertTrue(h.state.needsCentering)
    }

    @Test
    fun `total width equals tracks times wavelength`() {
        val h = host()
        h.compass(pageWidth = 1080, wavelength = 125, nowMs = 0L)
        assertEquals(8, h.state.trackCount)
        assertEquals(80, h.state.remainder)
        assertEquals(1000, h.state.totalWidth)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        // eventTotal 仅在 dispatch 内 +1（Host.kt:43）；走公开 compass 绕过 dispatch 不计 eventTotal，故改走 Compass 事件。
        h.dispatch(WavefreqEvent.Compass(pageWidth = 1080, wavelength = 120, nowMs = 0L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.compass(pageWidth = 1080, wavelength = 120, nowMs = 0L)
        h.dispatch(WavefreqEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals(0, h.state.trackCount)
        assertEquals(WavefreqStage.Empty, h.stage)
        // onReset 仅复位面孔/标记/阶段，累计统计留存不清零；compass 就绪路径 finishedCount=1（Host.kt:90,111）。
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `compass event through dispatch`() {
        val h = host()
        h.dispatch(WavefreqEvent.Compass(pageWidth = 1080, wavelength = 120, nowMs = 12L))
        assertEquals(9, h.state.trackCount)
        assertEquals(WavefreqStage.Ready, h.stage)
        assertEquals(1, h.stats.eventTotal)
    }
}
