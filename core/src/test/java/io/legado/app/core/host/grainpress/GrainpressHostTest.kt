package io.legado.app.core.host.grainpress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压深装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 夹具纸厚 300 微米；压力口径 0–1000，凹深 = 压力 × 纸厚 整除 1000。
 */
class GrainpressHostTest {

    private fun host() = GrainpressHost()

    @Test
    fun `initial face is empty placeholder`() {
        val h = host()
        assertEquals(0, h.state.indentDepth)
        assertFalse(h.state.pierced)
        assertFalse(h.state.dangerBand)
        assertEquals(GrainpressStage.Empty, h.stage)
        assertEquals(GrainpressMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero pressure lands empty placeholder`() {
        val h = host()
        h.press(pressure = 0, thickness = 300, nowMs = 0L)
        assertEquals(0, h.state.indentDepth)
        assertFalse(h.state.pierced)
        assertEquals("grainpress.pressure_zero", h.state.copyKey)
        assertEquals(500, h.state.boost)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(GrainpressStage.Empty, h.stage)
    }

    @Test
    fun `moderate pressure yields ready emboss`() {
        val h = host()
        h.press(pressure = 400, thickness = 300, nowMs = 0L)
        assertEquals(120, h.state.indentDepth)
        assertFalse(h.state.pierced)
        assertFalse(h.state.dangerBand)
        assertEquals(400, h.state.recommendedPressure)
        assertEquals(0, h.state.boost)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(GrainpressStage.Ready, h.stage)
    }

    @Test
    fun `full pressure pierces through back`() {
        val h = host()
        h.press(pressure = 1000, thickness = 300, nowMs = 0L)
        assertEquals(300, h.state.indentDepth)
        assertTrue(h.state.pierced)
        assertEquals("grainpress.pierced", h.state.copyKey)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(GrainpressStage.Degraded, h.stage)
    }

    @Test
    fun `high pressure enters danger band without piercing`() {
        val h = host()
        h.press(pressure = 600, thickness = 300, nowMs = 0L)
        assertEquals(180, h.state.indentDepth)
        assertFalse(h.state.pierced)
        assertTrue(h.state.dangerBand)
        assertEquals("grainpress.danger", h.state.copyKey)
        assertEquals(GrainpressMark.DEGRADED, h.lastMark)
    }

    @Test
    fun `shallow pressure recommends boost`() {
        val h = host()
        h.press(pressure = 100, thickness = 300, nowMs = 0L)
        assertEquals(30, h.state.indentDepth)
        assertFalse(h.state.pierced)
        assertEquals(500, h.state.recommendedPressure)
        assertEquals(400, h.state.boost)
        assertEquals(GrainpressStage.Ready, h.stage)
    }

    @Test
    fun `pressure above range fails invalid`() {
        val h = host()
        h.press(pressure = 1001, thickness = 300, nowMs = 0L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(GrainpressMark.INVALID, h.lastMark)
        assertEquals("pressure-out-of-range", h.lastHint)
        assertEquals(GrainpressStage.Failed, h.stage)
    }

    @Test
    fun `negative pressure fails invalid`() {
        val h = host()
        h.press(pressure = -1, thickness = 300, nowMs = 0L)
        assertEquals(GrainpressMark.INVALID, h.lastMark)
        assertEquals(GrainpressStage.Failed, h.stage)
    }

    @Test
    fun `zero thickness fails invalid`() {
        val h = host()
        h.press(pressure = 500, thickness = 0, nowMs = 0L)
        assertEquals(GrainpressMark.INVALID, h.lastMark)
        assertEquals("non-positive-thickness", h.lastHint)
        assertEquals(GrainpressStage.Failed, h.stage)
    }

    @Test
    fun `negative thickness fails invalid`() {
        val h = host()
        h.press(pressure = 500, thickness = -10, nowMs = 0L)
        assertEquals(GrainpressStage.Failed, h.stage)
        assertEquals("thickness must be positive", h.reason)
    }

    @Test
    fun `negative time fails invalid`() {
        val h = host()
        h.press(pressure = 500, thickness = 300, nowMs = -1L)
        assertEquals(GrainpressMark.INVALID, h.lastMark)
        assertEquals("negative-time", h.lastHint)
        assertEquals(GrainpressStage.Failed, h.stage)
    }

    @Test
    fun `full pressure on thin paper pierces`() {
        val h = host()
        h.press(pressure = 1000, thickness = 100, nowMs = 0L)
        assertEquals(100, h.state.indentDepth)
        assertTrue(h.state.pierced)
    }

    @Test
    fun `pierced face copy key is stable`() {
        val h = host()
        h.press(pressure = 900, thickness = 300, nowMs = 0L)
        assertEquals(270, h.state.indentDepth)
        assertTrue(h.state.pierced)
        assertEquals("grainpress.pierced", h.state.copyKey)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        h.press(pressure = 400, thickness = 300, nowMs = 0L)
        val snap = h.stats.snapshot()
        // eventTotal 只在 dispatch 入口累计；直接调 press 量取方法、未走 dispatch，故 eventTotal=0
        assertEquals(0, snap["eventTotal"])
        assertEquals(1, snap["finishedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `reset returns to empty placeholder`() {
        val h = host()
        h.press(pressure = 400, thickness = 300, nowMs = 0L)
        h.dispatch(GrainpressEvent.Reset)
        assertEquals(0, h.state.indentDepth)
        assertEquals(GrainpressStage.Empty, h.stage)
        // Reset 只清面孔状态、不清累计统计，finishedCount 保留 press 成功的 1
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `press event through dispatch`() {
        val h = host()
        h.dispatch(GrainpressEvent.Press(pressure = 400, thickness = 300, nowMs = 12L))
        assertEquals(120, h.state.indentDepth)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(GrainpressStage.Ready, h.stage)
    }

    // 边界 · 凹深恰达纸厚一半判逼近透背，尚未透背。
    @Test
    fun `indent at half thickness enters danger band`() {
        val h = host()
        h.press(pressure = 500, thickness = 300, nowMs = 0L)
        assertEquals(150, h.state.indentDepth)
        assertFalse(h.state.pierced)
        assertTrue(h.state.dangerBand)
    }

    @Test
    fun `就绪逼近非法分项计数回查`() {
        val h = host()
        h.press(pressure = 400, thickness = 300, nowMs = 0L)
        h.press(pressure = 600, thickness = 300, nowMs = 0L)
        h.press(pressure = 1001, thickness = 300, nowMs = 0L)
        // 直接调 press 未走 dispatch，eventTotal=0
        assertEquals(0, h.stats.eventTotal)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.invalidCount)
    }
}
