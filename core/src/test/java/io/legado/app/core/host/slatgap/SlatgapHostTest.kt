package io.legado.app.core.host.slatgap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 简缝张力单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SlatgapHostTest {

    private fun hostMeasured(gap: Int, width: Int, tension: Int, nowMs: Long = 1000L): SlatgapHost {
        val h = SlatgapHost()
        h.dispatch(SlatgapEvent.Measure(gap, width, tension, nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with zero gap`() {
        val h = SlatgapHost()
        assertEquals(SlatgapStage.Empty, h.stage)
        assertEquals(0, h.state.actualGap)
        assertFalse(h.state.curled)
        assertEquals(0, h.state.suggestedTension)
    }

    @Test
    fun `narrow gap within fifth lands ready`() {
        val h = hostMeasured(gap = 10, width = 60, tension = 300)
        assertEquals(SlatgapStage.Ready, h.stage)
        assertFalse(h.state.curled)
        assertEquals(7, h.state.actualGap)
        assertEquals(0, h.state.suggestedTension)
    }

    @Test
    fun `gap above fifth is curled with suggested tension`() {
        val h = hostMeasured(gap = 20, width = 60, tension = 0)
        assertTrue(h.state.curled)
        assertEquals(20, h.state.actualGap)
        assertEquals(400, h.state.suggestedTension)
        assertEquals(1, h.stats.curledCount)
    }

    @Test
    fun `tension above max clamps to one thousand`() {
        val h = hostMeasured(gap = 10, width = 60, tension = 1500)
        assertEquals(1000, h.state.tension)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SlatgapStage.Degraded, h.stage)
        assertEquals(0, h.state.actualGap)
    }

    @Test
    fun `negative tension clamps to zero`() {
        val h = hostMeasured(gap = 10, width = 60, tension = -50)
        assertEquals(0, h.state.tension)
        assertEquals(10, h.state.actualGap)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non positive width fails invalid`() {
        val h = hostMeasured(gap = 10, width = 0, tension = 100)
        assertEquals(SlatgapStage.Failed, h.stage)
        assertEquals("width-non-positive", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative gap fails invalid`() {
        val h = hostMeasured(gap = -1, width = 60, tension = 100)
        assertEquals(SlatgapStage.Failed, h.stage)
        assertEquals("gap-negative", h.lastHint)
    }

    @Test
    fun `zero gap lands empty placeholder`() {
        val h = hostMeasured(gap = 0, width = 60, tension = 100)
        assertEquals(SlatgapStage.Empty, h.stage)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals("gap-zero", h.lastHint)
    }

    @Test
    fun `negative now ms fails invalid`() {
        val h = hostMeasured(gap = 10, width = 60, tension = 100, nowMs = -9L)
        assertEquals(SlatgapStage.Failed, h.stage)
        assertEquals("negative-time", h.lastHint)
    }

    @Test
    fun `actual gap shrinks proportionally with tension`() {
        val h = hostMeasured(gap = 50, width = 100, tension = 200)
        assertEquals(40, h.state.actualGap)
    }

    @Test
    fun `gap equal to fifth is not curled`() {
        val h = hostMeasured(gap = 5, width = 25, tension = 0)
        assertFalse(h.state.curled)
        assertEquals(0, h.state.suggestedTension)
    }

    @Test
    fun `gap one above fifth is curled`() {
        val h = hostMeasured(gap = 6, width = 25, tension = 0)
        assertTrue(h.state.curled)
        assertEquals(166, h.state.suggestedTension)
    }

    @Test
    fun `zero tension leaves gap untouched`() {
        val h = hostMeasured(gap = 30, width = 100, tension = 0)
        assertEquals(30, h.state.actualGap)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostMeasured(gap = 20, width = 60, tension = 0)
        h.dispatch(SlatgapEvent.Reset)
        assertEquals(SlatgapStage.Empty, h.stage)
        assertEquals(0, h.state.actualGap)
        assertFalse(h.state.curled)
    }

    @Test
    fun `curled batch also counts finished once`() {
        val h = hostMeasured(gap = 20, width = 60, tension = 0)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostMeasured(gap = 10, width = 60, tension = 1500)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = SlatgapStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
