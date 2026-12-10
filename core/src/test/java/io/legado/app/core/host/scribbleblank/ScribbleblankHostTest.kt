package io.legado.app.core.host.scribbleblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画布空态单测：逐条对照派单判据，断言均为具体值——改坏归类与文案键口径即变红。
 */
class ScribbleblankHostTest {

    private fun host() = ScribbleblankHost()

    @Test
    fun `no stroke maps no stroke copy key`() {
        val h = host()
        val r = h.inspect(0, 0, 100, 100, 1000L)
        assertEquals(BlankKind.NO_STROKE, r.report.kind)
        assertEquals(BlankMark.NO_STROKE, r.mark)
        assertEquals("scribble.blank.no_stroke", r.report.copyKey)
        assertTrue(r.report.suggestion.isNotEmpty())
        assertEquals(BlankStage.Empty, h.stage())
    }

    @Test
    fun `stroke with empty points maps empty points`() {
        val h = host()
        val r = h.inspect(1, 0, 100, 100, 1000L)
        assertEquals(BlankKind.EMPTY_POINTS, r.report.kind)
        assertEquals(BlankMark.EMPTY_POINTS, r.mark)
        assertEquals("scribble.blank.empty_points", r.report.copyKey)
        assertTrue(r.report.suggestion.isNotEmpty())
    }

    @Test
    fun `zero width canvas maps zero canvas`() {
        val h = host()
        val r = h.inspect(1, 5, 0, 100, 1000L)
        assertEquals(BlankKind.ZERO_CANVAS, r.report.kind)
        assertEquals(BlankMark.ZERO_CANVAS, r.mark)
        assertEquals("scribble.blank.zero_canvas", r.report.copyKey)
    }

    @Test
    fun `zero height canvas maps zero canvas`() {
        val h = host()
        val r = h.inspect(1, 5, 100, 0, 1000L)
        assertEquals(BlankKind.ZERO_CANVAS, r.report.kind)
        assertEquals("scribble.blank.zero_canvas", r.report.copyKey)
    }

    @Test
    fun `nonblank scene stays ready`() {
        val h = host()
        val r = h.inspect(2, 8, 100, 100, 1000L)
        assertEquals(BlankKind.NONE, r.report.kind)
        assertEquals(BlankMark.OK, r.mark)
        assertEquals("", r.report.copyKey)
        assertEquals(BlankStage.Ready, h.stage())
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        val r = h.inspect(0, 0, 100, 100, -1L)
        assertEquals(BlankMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
        assertEquals(BlankStage.Failed, h.stage())
    }

    @Test
    fun `negative stroke count fails`() {
        val h = host()
        val r = h.inspect(-1, 0, 100, 100, 1000L)
        assertEquals(BlankMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `negative point count fails`() {
        val h = host()
        val r = h.inspect(0, -1, 100, 100, 1000L)
        assertEquals(BlankMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `negative canvas width fails`() {
        val h = host()
        val r = h.inspect(1, 5, -1, 100, 1000L)
        assertEquals(BlankMark.INVALID, r.mark)
        assertTrue(r.reason.isNotEmpty())
    }

    @Test
    fun `zero stroke with orphan points lands degraded`() {
        val h = host()
        val r = h.inspect(0, 3, 100, 100, 1000L)
        assertEquals(BlankKind.NONE, r.report.kind)
        assertEquals(BlankStage.Degraded, h.stage())
    }

    @Test
    fun `each blank kind carries nonempty suggestion`() {
        val h = host()
        val noStroke = h.inspect(0, 0, 100, 100, 1000L)
        val emptyPoints = h.inspect(1, 0, 100, 100, 1000L)
        val zeroCanvas = h.inspect(1, 5, 0, 100, 1000L)
        assertTrue(noStroke.report.suggestion.isNotEmpty())
        assertTrue(emptyPoints.report.suggestion.isNotEmpty())
        assertTrue(zeroCanvas.report.suggestion.isNotEmpty())
    }

    @Test
    fun `stats record ready degraded no stroke empty points zero canvas invalid`() {
        val h = host()
        h.inspect(2, 8, 100, 100, 1000L)
        h.inspect(0, 3, 100, 100, 1000L)
        h.inspect(0, 0, 100, 100, 1000L)
        h.inspect(1, 0, 100, 100, 1000L)
        h.inspect(1, 5, 0, 100, 1000L)
        h.inspect(-1, 0, 100, 100, 1000L)
        val snap = h.stats().snapshot()
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(6L, snap["inspects"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["noStroke"])
        assertEquals(1L, snap["emptyPoints"])
        assertEquals(1L, snap["zeroCanvas"])
        assertEquals(1L, snap["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.inspect(2, 8, 100, 100, 1000L)
        h.accept(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage())
        assertEquals(0, h.state().report.strokeCount)
    }
}
