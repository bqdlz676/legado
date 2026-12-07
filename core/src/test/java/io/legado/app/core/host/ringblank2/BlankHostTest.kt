package io.legado.app.core.host.ringblank2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态文案单测：正例（参数齐备）/ 边界（三空态命中与优先级）/
 * 非法（负数、事件缺失）三类齐，断言均为具体值。
 */
class BlankHostTest {

    private fun host() = BlankHost()

    @Test
    fun `ready survey returns ready key`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 30, 4, 1000L))
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals("ring.blank.ready", h.state.textKey)
        assertEquals(BlankCause.NONE, h.state.cause)
        assertEquals(BlankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `rings zero maps to rings blank key`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(0, 30, 4, 1001L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("ring.blank.rings.zero", h.state.textKey)
        assertEquals(BlankCause.RINGS_ZERO, h.state.cause)
        assertEquals(BlankMark.RINGS_ZERO, h.lastMark)
    }

    @Test
    fun `zero diameter maps to illegal diameter key`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 0, 4, 1002L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("ring.blank.diameter.illegal", h.state.textKey)
        assertEquals(BlankCause.DIAMETER_ILLEGAL, h.state.cause)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
    }

    @Test
    fun `negative diameter settles failed`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, -1, 4, 1003L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals("ring.blank.invalid", h.state.textKey)
        assertEquals(BlankCause.INVALID, h.state.cause)
    }

    @Test
    fun `zero line width maps to line blank key`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 30, 0, 1004L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("ring.blank.line.zero", h.state.textKey)
        assertEquals(BlankCause.LINE_ZERO, h.state.cause)
        assertEquals(BlankMark.LINE_ZERO, h.lastMark)
    }

    @Test
    fun `rings zero wins over diameter and line zero`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(0, 0, 0, 1005L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("ring.blank.rings.zero", h.state.textKey)
        assertEquals(BlankCause.RINGS_ZERO, h.state.cause)
    }

    @Test
    fun `diameter zero wins over line zero`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 0, 0, 1006L))
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("ring.blank.diameter.illegal", h.state.textKey)
        assertEquals(BlankCause.DIAMETER_ILLEGAL, h.state.cause)
    }

    @Test
    fun `ready suggestion carries concrete wording`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 30, 4, 1007L))
        assertEquals("压印参数齐备，可落版", h.state.suggestion)
    }

    @Test
    fun `reset settles empty with reset key`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 30, 4, 1008L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals("ring.blank.reset", h.state.textKey)
        assertEquals(BlankCause.NONE, h.state.cause)
    }

    @Test
    fun `invalid event settles failed with reason`() {
        val h = host()
        h.dispatch(BlankEvent.Invalid("survey missing", 1009L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals("survey missing", h.reason)
    }

    @Test
    fun `stats record survey and blank count`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(0, 30, 4, 1010L))
        h.dispatch(BlankEvent.Survey(3, 30, 4, 1011L))
        assertEquals(2, h.stats.surveyCount)
        assertEquals(1, h.stats.blankCount)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `negative rings settles failed`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(-1, 30, 4, 1012L))
        assertEquals(BlankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative line width settles failed`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 30, -2, 1013L))
        assertEquals(BlankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `rings zero cause pairs with rings blank key`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(0, 12, 3, 1014L))
        assertEquals(BlankCause.RINGS_ZERO, h.state.cause)
        assertEquals("ring.blank.rings.zero", h.state.textKey)
    }

    @Test
    fun `last ms comes from event parameter`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 30, 4, 20240104L))
        assertEquals(20240104L, h.stats.lastMs)
    }

    @Test
    fun `event total counts every dispatch`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(3, 30, 4, 1015L))
        h.dispatch(BlankEvent.Reset)
        h.dispatch(BlankEvent.Invalid("x", 1016L))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `blank suggestion is non empty`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(0, 30, 4, 1017L))
        assertTrue(h.state.suggestion.isNotEmpty())
    }

    @Test
    fun `ready snapshot echoes input numbers`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(6, 42, 5, 1018L))
        assertEquals(6, h.state.rings)
        assertEquals(42, h.state.outerDiameter)
        assertEquals(5, h.state.lineWidth)
    }

    @Test
    fun `ready count increments on valid survey`() {
        val h = host()
        h.dispatch(BlankEvent.Survey(2, 16, 3, 1019L))
        h.dispatch(BlankEvent.Survey(4, 24, 2, 1020L))
        assertEquals(2, h.stats.readyCount)
    }
}
