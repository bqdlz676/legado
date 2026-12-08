package io.legado.app.core.host.scaleshift

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鳞纹错位装配纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ScaleshiftHostTest {

    private fun host() = ScaleshiftHost()

    private fun arrange(h: ScaleshiftHost, offset: Int, diam: Int, rows: Int, nowMs: Long = 0L) {
        h.dispatch(ShiftEvent.Arrange(staggerOffset = offset, scaleDiameter = diam, rowCount = rows, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with no arrange`() {
        val h = host()
        assertEquals(0, h.state.effectiveOffset)
        assertEquals(0, h.state.halfRows)
        assertFalse(h.state.overlap)
        assertEquals(ShiftStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `half diameter offset interlocks without overlap`() {
        val h = host()
        arrange(h, 15, 30, 4)
        assertEquals(15, h.state.effectiveOffset)
        assertFalse(h.state.overlap)
        assertEquals(2, h.state.halfRows)
        assertEquals(2, h.state.pairedRows)
        assertEquals(15, h.state.mirrorOffset)
        assertEquals(0, h.state.leadGap)
        assertEquals(ShiftMark.READY, h.lastMark)
        assertEquals(ShiftStage.Ready, h.stage)
    }

    @Test
    fun `small offset overlaps and degrades`() {
        val h = host()
        arrange(h, 10, 30, 4)
        assertEquals(10, h.state.effectiveOffset)
        assertTrue(h.state.overlap)
        assertEquals(5, h.state.leadGap)
        assertEquals(20, h.state.mirrorOffset)
        assertEquals(ShiftMark.OVERLAP, h.lastMark)
        assertEquals("shift-overlap-offset", h.lastHint)
        assertEquals(ShiftStage.Degraded, h.stage)
    }

    @Test
    fun `offset wraps modulo one diameter cycle`() {
        val h = host()
        arrange(h, 40, 30, 4)
        assertEquals(10, h.state.effectiveOffset)
        assertTrue(h.state.overlap)
    }

    @Test
    fun `zero offset overlaps fully`() {
        val h = host()
        arrange(h, 0, 30, 4)
        assertEquals(0, h.state.effectiveOffset)
        assertTrue(h.state.overlap)
        assertEquals(15, h.state.leadGap)
    }

    @Test
    fun `odd row count splits into half and paired rows`() {
        val h = host()
        arrange(h, 15, 30, 7)
        assertEquals(3, h.state.halfRows)
        assertEquals(4, h.state.pairedRows)
    }

    @Test
    fun `even row count splits evenly`() {
        val h = host()
        arrange(h, 15, 30, 8)
        assertEquals(4, h.state.halfRows)
        assertEquals(4, h.state.pairedRows)
    }

    @Test
    fun `zero diameter lands empty`() {
        val h = host()
        arrange(h, 15, 0, 4)
        assertEquals(ShiftMark.DIAM_ZERO, h.lastMark)
        assertEquals("shift-diam-zero", h.lastHint)
        assertEquals(ShiftStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero row count lands empty`() {
        val h = host()
        arrange(h, 15, 30, 0)
        assertEquals(ShiftMark.ROW_ZERO, h.lastMark)
        assertEquals("shift-row-zero", h.lastHint)
        assertEquals(ShiftStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative offset fails`() {
        val h = host()
        arrange(h, -1, 30, 4)
        assertEquals(ShiftMark.INVALID, h.lastMark)
        assertEquals(ShiftStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        arrange(h, 15, -2, 4)
        assertEquals(ShiftStage.Failed, h.stage)
        assertEquals(ShiftMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative row count fails`() {
        val h = host()
        arrange(h, 15, 30, -3)
        assertEquals(ShiftStage.Failed, h.stage)
        assertEquals(ShiftMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `non overlap offset above half keeps lead gap`() {
        val h = host()
        arrange(h, 20, 30, 4)
        assertEquals(20, h.state.effectiveOffset)
        assertFalse(h.state.overlap)
        assertEquals(5, h.state.leadGap)
        assertEquals(10, h.state.mirrorOffset)
        assertEquals(ShiftStage.Ready, h.stage)
    }

    @Test
    fun `offset exactly half of even diameter does not overlap`() {
        val h = host()
        arrange(h, 10, 20, 4)
        assertEquals(10, h.state.effectiveOffset)
        assertFalse(h.state.overlap)
        assertEquals(0, h.state.leadGap)
    }

    @Test
    fun `reset clears arrange and restores empty`() {
        val h = host()
        arrange(h, 15, 30, 4)
        h.dispatch(ShiftEvent.Reset)
        assertEquals(0, h.state.effectiveOffset)
        assertEquals(0, h.state.halfRows)
        assertEquals(ShiftStage.Empty, h.stage)
        assertEquals(ShiftMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        arrange(h, 15, 30, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(4, snap["rowTotal"])
        assertEquals(15, snap["offsetTotal"])
        assertEquals(0, snap["overlapCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed arrange keeps previous valid result`() {
        val h = host()
        arrange(h, 15, 30, 4)
        arrange(h, -2, 30, 4)
        assertEquals(15, h.state.effectiveOffset)
        assertEquals(4, h.state.rowCount)
        assertEquals(ShiftStage.Failed, h.stage)
    }
}
