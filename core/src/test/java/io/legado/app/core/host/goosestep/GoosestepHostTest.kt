package io.legado.app.core.host.goosestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 雁阵纹压印·相邻雁距纯 JVM 单测：正例（间距合规）/ 边界（距宽相等相切、距窄一像素）/
 * 非法（雁距为负、雁宽为负、雁宽或雁距为零）三类齐，断言均为具体值。
 */
class GoosestepHostTest {

    private fun host() = GoosestepHost()

    private fun step(h: GoosestepHost, gap: Int, width: Int, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Step(gooseGap = gap, gooseWidth = width, nowMs = nowMs))
    }

    @Test
    fun `ready when gap clears the goose width`() {
        val h = host()
        step(h, 20, 12)
        assertFalse(h.state.overlapped)
        assertEquals(20, h.state.suggestedGap)
        assertEquals(8, h.state.clearance)
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(StepMark.READY, h.lastMark)
    }

    @Test
    fun `degraded when gap is narrower than width`() {
        val h = host()
        step(h, 10, 12)
        assertTrue(h.state.overlapped)
        assertEquals(12, h.state.suggestedGap)
        assertEquals(-2, h.state.clearance)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(StepMark.OVERLAP, h.lastMark)
        assertEquals("goosestep-overlap", h.lastHint)
        assertEquals(1, h.stats.overlapCount)
    }

    @Test
    fun `boundary gap equal to width stays ready`() {
        val h = host()
        step(h, 12, 12)
        assertFalse(h.state.overlapped)
        assertEquals(12, h.state.suggestedGap)
        assertEquals(0, h.state.clearance)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `gap one below width overlaps`() {
        val h = host()
        step(h, 11, 12)
        assertTrue(h.state.overlapped)
        assertEquals(12, h.state.suggestedGap)
        assertEquals(-1, h.state.clearance)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `empty when gap is zero`() {
        val h = host()
        step(h, 0, 8)
        assertEquals(StepMark.GAP_ZERO, h.lastMark)
        assertEquals("goosestep-gap-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `empty when width is zero`() {
        val h = host()
        step(h, 8, 0)
        assertEquals(StepMark.WIDTH_ZERO, h.lastMark)
        assertEquals("goosestep-width-zero", h.lastHint)
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `failed when gap is negative`() {
        val h = host()
        step(h, -1, 5)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals("goosestep-invalid-input", h.lastHint)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `failed when width is negative`() {
        val h = host()
        step(h, 5, -2)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
    }

    @Test
    fun `equal small gap and width stay ready`() {
        val h = host()
        step(h, 3, 3)
        assertFalse(h.state.overlapped)
        assertEquals(3, h.state.suggestedGap)
        assertEquals(0, h.state.clearance)
    }

    @Test
    fun `tiny gap against broad width overlaps badly`() {
        val h = host()
        step(h, 1, 100)
        assertTrue(h.state.overlapped)
        assertEquals(100, h.state.suggestedGap)
        assertEquals(-99, h.state.clearance)
        assertEquals(StepStage.Degraded, h.stage)
    }

    @Test
    fun `large gap against narrow width stays ready`() {
        val h = host()
        step(h, 100, 10)
        assertFalse(h.state.overlapped)
        assertEquals(100, h.state.suggestedGap)
        assertEquals(90, h.state.clearance)
    }

    @Test
    fun `narrow gap nine against width five overlaps`() {
        val h = host()
        step(h, 5, 9)
        assertTrue(h.state.overlapped)
        assertEquals(9, h.state.suggestedGap)
        assertEquals(-4, h.state.clearance)
    }

    @Test
    fun `negative gap beats zero width into failed`() {
        val h = host()
        step(h, -1, 0)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(StepMark.INVALID, h.lastMark)
    }

    @Test
    fun `gap sixteen against width seven stays ready`() {
        val h = host()
        step(h, 16, 7)
        assertFalse(h.state.overlapped)
        assertEquals(16, h.state.suggestedGap)
        assertEquals(9, h.state.clearance)
    }

    @Test
    fun `gap seven against width sixteen overlaps`() {
        val h = host()
        step(h, 7, 16)
        assertTrue(h.state.overlapped)
        assertEquals(16, h.state.suggestedGap)
        assertEquals(-9, h.state.clearance)
    }

    @Test
    fun `boundary gap twenty four equal width twenty four`() {
        val h = host()
        step(h, 24, 24)
        assertFalse(h.state.overlapped)
        assertEquals(24, h.state.suggestedGap)
        assertEquals(0, h.state.clearance)
    }

    @Test
    fun `gap two against width six records overlap count`() {
        val h = host()
        step(h, 2, 6)
        assertTrue(h.state.overlapped)
        assertEquals(6, h.state.suggestedGap)
        assertEquals(-4, h.state.clearance)
        assertEquals(1, h.stats.overlapCount)
        assertEquals(2, h.stats.gapTotal)
        assertEquals(6, h.stats.widthTotal)
    }

    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        step(h, 20, 12)
        h.dispatch(StepEvent.Reset)
        assertEquals(0, h.state.clearance)
        assertFalse(h.state.overlapped)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(20, h.stats.gapTotal)
        assertEquals(12, h.stats.widthTotal)
    }

    @Test
    fun `重叠空态非法分项计数回查`() {
        val h = host()
        step(h, 10, 12)
        step(h, 0, 8)
        step(h, -1, 5)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.overlapCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `两条合规雁距雁宽合计回查`() {
        val h = host()
        step(h, 20, 12)
        step(h, 16, 7)
        assertEquals(36, h.stats.gapTotal)
        assertEquals(19, h.stats.widthTotal)
    }
}
