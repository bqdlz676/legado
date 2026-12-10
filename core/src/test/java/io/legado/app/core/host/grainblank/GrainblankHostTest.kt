package io.legado.app.core.host.grainblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态排查单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 三种空态：波长为零 / 压力为零 / 纸厚非法；优先级 纸厚 > 压力 > 波长。
 */
class GrainblankHostTest {

    private fun host() = GrainblankHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(BlankCase.NONE, h.state.case)
        assertEquals("", h.state.copyKey)
        assertFalse(h.state.actionable)
        assertEquals(GrainblankStage.Empty, h.stage)
        assertEquals(GrainblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero wavelength lands wavelength blank`() {
        val h = host()
        h.inspect(wavelength = 0, pressure = 500, thickness = 300, nowMs = 0L)
        assertEquals(BlankCase.WAVELENGTH_ZERO, h.state.case)
        assertEquals("grainblank.wavelength_zero", h.state.copyKey)
        assertTrue(h.state.suggestion.isNotEmpty())
        assertTrue(h.state.actionable)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(GrainblankStage.Empty, h.stage)
    }

    @Test
    fun `zero pressure lands pressure blank`() {
        val h = host()
        h.inspect(wavelength = 120, pressure = 0, thickness = 300, nowMs = 0L)
        assertEquals(BlankCase.PRESSURE_ZERO, h.state.case)
        assertEquals("grainblank.pressure_zero", h.state.copyKey)
        assertTrue(h.state.actionable)
        assertEquals(GrainblankMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero thickness lands thickness blank`() {
        val h = host()
        h.inspect(wavelength = 120, pressure = 500, thickness = 0, nowMs = 0L)
        assertEquals(BlankCase.THICKNESS_ILLEGAL, h.state.case)
        assertEquals("grainblank.thickness_illegal", h.state.copyKey)
        assertFalse(h.state.actionable)
        assertEquals(GrainblankStage.Empty, h.stage)
    }

    @Test
    fun `negative thickness lands thickness blank`() {
        val h = host()
        h.inspect(wavelength = 120, pressure = 500, thickness = -1, nowMs = 0L)
        assertEquals(BlankCase.THICKNESS_ILLEGAL, h.state.case)
        assertEquals("填写合法纸厚（微米，须为正整数）后重试", h.state.suggestion)
    }

    @Test
    fun `valid parameters yield ready face`() {
        val h = host()
        h.inspect(wavelength = 120, pressure = 500, thickness = 300, nowMs = 0L)
        assertEquals(BlankCase.NONE, h.state.case)
        assertEquals("grainblank.ready", h.state.copyKey)
        assertTrue(h.state.actionable)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(GrainblankStage.Ready, h.stage)
    }

    @Test
    fun `thickness illegal outranks pressure and wavelength blank`() {
        val h = host()
        h.inspect(wavelength = 0, pressure = 0, thickness = 0, nowMs = 0L)
        assertEquals(BlankCase.THICKNESS_ILLEGAL, h.state.case)
        assertEquals("thickness-illegal", h.lastHint)
    }

    @Test
    fun `pressure blank outranks wavelength blank`() {
        val h = host()
        h.inspect(wavelength = 0, pressure = 0, thickness = 300, nowMs = 0L)
        assertEquals(BlankCase.PRESSURE_ZERO, h.state.case)
        assertEquals("pressure-zero", h.lastHint)
    }

    @Test
    fun `negative wavelength fails invalid`() {
        val h = host()
        h.inspect(wavelength = -1, pressure = 500, thickness = 300, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(GrainblankMark.INVALID, h.lastMark)
        assertEquals("negative-wavelength", h.lastHint)
        assertEquals(GrainblankStage.Failed, h.stage)
    }

    @Test
    fun `negative pressure fails invalid`() {
        val h = host()
        h.inspect(wavelength = 120, pressure = -1, thickness = 300, nowMs = 0L)
        assertEquals(GrainblankMark.INVALID, h.lastMark)
        assertEquals("negative-pressure", h.lastHint)
        assertEquals(GrainblankStage.Failed, h.stage)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.inspect(wavelength = 120, pressure = 500, thickness = 300, nowMs = -1L)
        assertEquals(GrainblankMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(GrainblankStage.Failed, h.stage)
    }

    @Test
    fun `wavelength zero suggestion is concrete`() {
        val h = host()
        h.inspect(wavelength = 0, pressure = 500, thickness = 300, nowMs = 0L)
        assertEquals("增大纹理波长至正值后重试", h.state.suggestion)
    }

    @Test
    fun `pressure zero suggestion is concrete`() {
        val h = host()
        h.inspect(wavelength = 120, pressure = 0, thickness = 300, nowMs = 0L)
        assertEquals("提高压纹压力至正值后重试", h.state.suggestion)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.inspect(wavelength = 0, pressure = 500, thickness = 300, nowMs = 0L)
        val snap = h.stats.snapshot()
        // eventTotal 只在 dispatch 入口累计；直接调 inspect 量取方法、未走 dispatch，故 eventTotal=0
        assertEquals(0, snap["eventTotal"])
        assertEquals(1, snap["placeholderCount"])
        assertEquals(0, snap["finishedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.inspect(wavelength = 120, pressure = 500, thickness = 300, nowMs = 0L)
        h.dispatch(GrainblankEvent.Reset)
        assertEquals("", h.state.copyKey)
        assertEquals(BlankCase.NONE, h.state.case)
        assertEquals(GrainblankStage.Empty, h.stage)
    }

    @Test
    fun `inspect event through dispatch`() {
        val h = host()
        h.dispatch(GrainblankEvent.Inspect(wavelength = 120, pressure = 500, thickness = 300, nowMs = 12L))
        assertEquals(BlankCase.NONE, h.state.case)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(GrainblankStage.Ready, h.stage)
    }

    @Test
    fun `占位完成非法分项计数回查`() {
        val h = host()
        h.inspect(wavelength = 0, pressure = 500, thickness = 300, nowMs = 0L)
        h.inspect(wavelength = 120, pressure = 500, thickness = 300, nowMs = 0L)
        h.inspect(wavelength = -1, pressure = 500, thickness = 300, nowMs = 0L)
        // 直接调 inspect 未走 dispatch，eventTotal=0
        assertEquals(0, h.stats.eventTotal)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `负压力优先于负波长判非法`() {
        val h = host()
        h.inspect(wavelength = -1, pressure = -1, thickness = 300, nowMs = 0L)
        assertEquals("negative-pressure", h.lastHint)
        assertEquals(GrainblankStage.Failed, h.stage)
    }
}
