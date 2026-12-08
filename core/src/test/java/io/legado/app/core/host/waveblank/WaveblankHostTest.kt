package io.legado.app.core.host.waveblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态审查单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 三种空态各自收口文案键与建议；齐备参数按整数口径审查。
 */
class WaveblankHostTest {

    private fun host() = WaveblankHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.blankKind)
        assertEquals("", h.state.suggestion)
        assertEquals(WaveblankStage.Empty, h.stage)
        assertEquals(WaveblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `valid parameters review ready`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = 40, pageWidth = 1080, nowMs = 0L)
        assertEquals("none", h.state.blankKind)
        assertEquals("", h.state.copyKey)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(WaveblankStage.Ready, h.stage)
    }

    @Test
    fun `wavelength zero opens wavelength blank`() {
        val h = host()
        h.audit(wavelength = 0, amplitude = 40, pageWidth = 1080, nowMs = 0L)
        assertEquals("wavelength-zero", h.state.blankKind)
        assertEquals("waveblank.wavelength.zero", h.state.copyKey)
        assertEquals("请把波纹波长设定为大于 0 的整数", h.state.suggestion)
        assertEquals(WaveblankMark.EMPTY, h.lastMark)
        assertEquals(WaveblankStage.Empty, h.stage)
    }

    @Test
    fun `negative amplitude fails illegal blank`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = -1, pageWidth = 1080, nowMs = 0L)
        assertEquals("amplitude-illegal", h.state.blankKind)
        assertEquals("waveblank.amplitude.illegal", h.state.copyKey)
        assertEquals("振幅不得为负，请改为非负整数", h.state.suggestion)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(WaveblankMark.INVALID, h.lastMark)
        assertEquals(WaveblankStage.Failed, h.stage)
    }

    @Test
    fun `page width zero opens width blank`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = 40, pageWidth = 0, nowMs = 0L)
        assertEquals("pagewidth-zero", h.state.blankKind)
        assertEquals("waveblank.pagewidth.zero", h.state.copyKey)
        assertEquals("版心宽度为 0，请先校准版心宽度", h.state.suggestion)
        assertEquals(WaveblankStage.Empty, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = 40, pageWidth = 1080, nowMs = -1L)
        assertEquals(WaveblankMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(WaveblankStage.Failed, h.stage)
    }

    @Test
    fun `zero amplitude flat degrades`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = 0, pageWidth = 1080, nowMs = 0L)
        assertEquals("flat", h.lastHint)
        assertEquals(WaveblankMark.DEGRADED, h.lastMark)
        assertEquals(WaveblankStage.Degraded, h.stage)
    }

    @Test
    fun `negative wavelength fails invalid`() {
        val h = host()
        h.audit(wavelength = -1, amplitude = 40, pageWidth = 1080, nowMs = 0L)
        assertEquals("non-positive-wavelength", h.lastHint)
        assertEquals(WaveblankStage.Failed, h.stage)
        assertEquals("wavelength must be positive", h.reason)
    }

    @Test
    fun `negative page width fails invalid`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = 40, pageWidth = -1, nowMs = 0L)
        assertEquals("non-positive-pagewidth", h.lastHint)
        assertEquals(WaveblankStage.Failed, h.stage)
        assertEquals("page width must be positive", h.reason)
    }

    @Test
    fun `wavelength blank suggestion carries concrete fix`() {
        val h = host()
        h.audit(wavelength = 0, amplitude = 40, pageWidth = 1080, nowMs = 0L)
        assertTrue(h.state.suggestion.contains("波长"))
        assertTrue(h.state.suggestion.contains("大于 0"))
    }

    @Test
    fun `width blank suggestion carries concrete fix`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = 40, pageWidth = 0, nowMs = 0L)
        assertTrue(h.state.suggestion.contains("版心"))
        assertTrue(h.state.suggestion.contains("校准"))
    }

    @Test
    fun `illegal amplitude suggestion carries concrete fix`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = -1, pageWidth = 1080, nowMs = 0L)
        assertTrue(h.state.suggestion.contains("振幅"))
        assertTrue(h.state.suggestion.contains("非负"))
    }

    @Test
    fun `blank review increments placeholder counter`() {
        val h = host()
        h.audit(wavelength = 0, amplitude = 40, pageWidth = 1080, nowMs = 0L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["placeholderCount"])
        assertEquals(0, snap["finishedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `valid snapshot carries concrete counters`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = 40, pageWidth = 1080, nowMs = 0L)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["placeholderCount"])
        assertEquals(0, snap["clampedCount"])
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.audit(wavelength = 120, amplitude = 40, pageWidth = 1080, nowMs = 0L)
        h.dispatch(WaveblankEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.blankKind)
        assertEquals(WaveblankStage.Empty, h.stage)
        assertEquals(0, h.stats.finishedCount)
    }

    @Test
    fun `audit event through dispatch`() {
        val h = host()
        h.dispatch(WaveblankEvent.Audit(wavelength = 120, amplitude = 40, pageWidth = 1080, nowMs = 12L))
        assertEquals("none", h.state.blankKind)
        assertEquals(WaveblankStage.Ready, h.stage)
        assertEquals(1, h.stats.eventTotal)
    }
}
