package io.legado.app.core.host.slatbind

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 束绳几何单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SlatbindHostTest {

    private fun hostBound(count: Int, width: Int, height: Int, cords: Int, nowMs: Long = 1000L): SlatbindHost {
        val h = SlatbindHost()
        h.dispatch(SlatbindEvent.Bind(count, width, height, cords, nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with all geometry zero`() {
        val h = SlatbindHost()
        assertEquals(SlatbindStage.Empty, h.stage)
        assertEquals(0, h.state.passLength)
        assertEquals(0, h.state.totalRope)
        assertEquals(0, h.state.cordsNeeded)
    }

    @Test
    fun `clean batch lands ready with pass length count times width`() {
        val h = hostBound(count = 4, width = 10, height = 12, cords = 2)
        assertEquals(SlatbindStage.Ready, h.stage)
        assertEquals(40, h.state.passLength)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `total rope adds knot extra per cord on top of pass length`() {
        val h = hostBound(count = 2, width = 5, height = 8, cords = 3)
        assertEquals(10, h.state.passLength)
        assertEquals(45, h.state.totalRope)
    }

    @Test
    fun `cords needed rounds up by spacing and stays at least one`() {
        val short = hostBound(count = 2, width = 5, height = 1, cords = 1)
        assertEquals(1, short.state.cordsNeeded)
        val exact = hostBound(count = 2, width = 5, height = 4, cords = 1)
        assertEquals(1, exact.state.cordsNeeded)
        val over = hostBound(count = 2, width = 5, height = 5, cords = 1)
        assertEquals(2, over.state.cordsNeeded)
        val tall = hostBound(count = 2, width = 5, height = 12, cords = 1)
        assertEquals(3, tall.state.cordsNeeded)
    }

    @Test
    fun `pass length multiplies count and width`() {
        val h = hostBound(count = 3, width = 7, height = 8, cords = 1)
        assertEquals(21, h.state.passLength)
    }

    @Test
    fun `zero count lands empty placeholder`() {
        val h = hostBound(count = 0, width = 10, height = 8, cords = 2)
        assertEquals(SlatbindStage.Empty, h.stage)
        assertEquals(SlatbindMark.EMPTY, h.lastMark)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals("count-zero", h.lastHint)
    }

    @Test
    fun `zero width fails invalid`() {
        val h = hostBound(count = 2, width = 0, height = 8, cords = 2)
        assertEquals(SlatbindStage.Failed, h.stage)
        assertEquals(SlatbindMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `zero height fails invalid`() {
        val h = hostBound(count = 2, width = 10, height = 0, cords = 2)
        assertEquals(SlatbindStage.Failed, h.stage)
        assertEquals("zero-dimension", h.lastHint)
    }

    @Test
    fun `zero cords fails invalid`() {
        val h = hostBound(count = 2, width = 10, height = 8, cords = 0)
        assertEquals(SlatbindStage.Failed, h.stage)
        assertEquals("cord-zero", h.lastHint)
    }

    @Test
    fun `negative count fails invalid`() {
        val h = hostBound(count = -1, width = 10, height = 8, cords = 2)
        assertEquals(SlatbindStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative now ms fails invalid without system clock`() {
        val h = hostBound(count = 2, width = 10, height = 8, cords = 2, nowMs = -5L)
        assertEquals(SlatbindStage.Failed, h.stage)
        assertEquals("negative-time", h.lastHint)
    }

    @Test
    fun `width above max clamps and lands degraded`() {
        val h = hostBound(count = 2, width = 9999, height = 8, cords = 1)
        assertEquals(SlatbindStage.Degraded, h.stage)
        assertEquals(4096, h.state.width)
        assertEquals(8192, h.state.passLength)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(SlatbindMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `height above max clamps and lands degraded`() {
        val h = hostBound(count = 2, width = 10, height = 9999, cords = 1)
        assertEquals(SlatbindStage.Degraded, h.stage)
        assertEquals(4096, h.state.height)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostBound(count = 4, width = 10, height = 12, cords = 2)
        h.dispatch(SlatbindEvent.Reset)
        assertEquals(SlatbindStage.Empty, h.stage)
        assertEquals(0, h.state.passLength)
        assertEquals(0, h.state.totalRope)
        assertEquals(0, h.state.cordsNeeded)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostBound(count = 2, width = 9999, height = 8, cords = 1)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["finishedCount"])
        val emptySnap = SlatbindStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `single slat keeps one cord and positive rope`() {
        val h = hostBound(count = 1, width = 3, height = 4, cords = 1)
        assertEquals(1, h.state.cordsNeeded)
        assertEquals(3, h.state.passLength)
        assertEquals(6, h.state.totalRope)
    }
}
