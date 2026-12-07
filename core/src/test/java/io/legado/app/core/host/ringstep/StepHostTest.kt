package io.legado.app.core.host.ringstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环阶间隙单测：正例（环距线宽齐备）/ 边界（隙等于线宽、环距极小、线宽越界）/
 * 非法（负数、事件缺失）三类齐，断言均为具体值。
 */
class StepHostTest {

    private fun host() = StepHost()

    @Test
    fun `ready wide spacing keeps gap`() {
        val h = host()
        h.dispatch(StepEvent.Trace(20, 4, 1000L))
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(16, h.state.gap)
        assertFalse(h.state.stuck)
        assertEquals(10, h.state.suggestedLineWidth)
    }

    @Test
    fun `gap equals spacing minus line width`() {
        val h = host()
        h.dispatch(StepEvent.Trace(15, 5, 1001L))
        assertEquals(10, h.state.gap)
    }

    @Test
    fun `gap within line width marks stuck`() {
        val h = host()
        h.dispatch(StepEvent.Trace(10, 6, 1002L))
        assertEquals(StepStage.Ready, h.stage)
        assertEquals(4, h.state.gap)
        assertTrue(h.state.stuck)
        assertEquals(StepMark.STUCK, h.lastMark)
    }

    @Test
    fun `gap equal line width boundary still stuck`() {
        val h = host()
        h.dispatch(StepEvent.Trace(8, 4, 1003L))
        assertEquals(4, h.state.gap)
        assertTrue(h.state.stuck)
    }

    @Test
    fun `suggested line width is half spacing`() {
        val h = host()
        h.dispatch(StepEvent.Trace(20, 4, 1004L))
        assertEquals(10, h.state.suggestedLineWidth)
    }

    @Test
    fun `tiny spacing suggests zero width`() {
        val h = host()
        h.dispatch(StepEvent.Trace(2, 1, 1005L))
        assertEquals(0, h.state.suggestedLineWidth)
        assertTrue(h.state.stuck)
    }

    @Test
    fun `line width beyond spacing degrades`() {
        val h = host()
        h.dispatch(StepEvent.Trace(5, 8, 1006L))
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(-3, h.state.gap)
        assertTrue(h.state.stuck)
        assertEquals(StepMark.DEGRADED, h.lastMark)
    }

    @Test
    fun `zero line width settles empty`() {
        val h = host()
        h.dispatch(StepEvent.Trace(20, 0, 1007L))
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.state.gap)
        assertEquals(StepMark.EMPTY, h.lastMark)
    }

    @Test
    fun `zero spacing settles empty`() {
        val h = host()
        h.dispatch(StepEvent.Trace(0, 4, 1008L))
        assertEquals(StepStage.Empty, h.stage)
    }

    @Test
    fun `negative spacing settles failed`() {
        val h = host()
        h.dispatch(StepEvent.Trace(-1, 4, 1009L))
        assertEquals(StepStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(StepMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative line width settles failed`() {
        val h = host()
        h.dispatch(StepEvent.Trace(20, -3, 1010L))
        assertEquals(StepStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `reset clears snapshot to empty`() {
        val h = host()
        h.dispatch(StepEvent.Trace(20, 4, 1011L))
        h.dispatch(StepEvent.Reset)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.state.gap)
        assertEquals(0, h.state.suggestedLineWidth)
    }

    @Test
    fun `invalid event settles failed with reason`() {
        val h = host()
        h.dispatch(StepEvent.Invalid("trace missing", 1012L))
        assertEquals(StepStage.Failed, h.stage)
        assertEquals("trace missing", h.reason)
    }

    @Test
    fun `stats record trace and stuck count`() {
        val h = host()
        h.dispatch(StepEvent.Trace(10, 6, 1013L))
        h.dispatch(StepEvent.Trace(20, 4, 1014L))
        assertEquals(2, h.stats.traceCount)
        assertEquals(1, h.stats.stuckCount)
    }

    @Test
    fun `suggested width never exceeds half spacing`() {
        val h = host()
        h.dispatch(StepEvent.Trace(21, 3, 1015L))
        assertEquals(10, h.state.suggestedLineWidth)
    }

    @Test
    fun `suggested width uses floor division`() {
        val h = host()
        h.dispatch(StepEvent.Trace(19, 3, 1016L))
        assertEquals(9, h.state.suggestedLineWidth)
    }

    @Test
    fun `last ms comes from event parameter`() {
        val h = host()
        h.dispatch(StepEvent.Trace(20, 4, 20240102L))
        assertEquals(20240102L, h.stats.lastMs)
    }

    @Test
    fun `event total counts every dispatch`() {
        val h = host()
        h.dispatch(StepEvent.Trace(20, 4, 1017L))
        h.dispatch(StepEvent.Reset)
        h.dispatch(StepEvent.Invalid("x", 1018L))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `stats spacing sum accumulates`() {
        val h = host()
        h.dispatch(StepEvent.Trace(20, 4, 1019L))
        h.dispatch(StepEvent.Trace(15, 5, 1020L))
        assertEquals(35, h.stats.spacingSum)
        assertEquals(9, h.stats.widthSum)
    }
}
