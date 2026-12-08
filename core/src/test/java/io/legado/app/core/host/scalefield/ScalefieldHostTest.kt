package io.legado.app.core.host.scalefield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 鳞纹版心铺排纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ScalefieldHostTest {

    private fun host() = ScalefieldHost()

    private fun layout(h: ScalefieldHost, width: Int, height: Int, diam: Int, nowMs: Long = 0L) {
        h.dispatch(FieldEvent.Layout(bodyWidth = width, bodyHeight = height, scaleDiameter = diam, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with no layout`() {
        val h = host()
        assertEquals(0, h.state.perRow)
        assertEquals(0, h.state.rows)
        assertEquals(0, h.state.totalScales)
        assertFalse(h.state.staggerNeeded)
        assertEquals(FieldStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `exact fit lays three by three scales`() {
        val h = host()
        layout(h, 90, 90, 30)
        assertEquals(3, h.state.perRow)
        assertEquals(3, h.state.rows)
        assertEquals(0, h.state.remainderWidth)
        assertEquals(0, h.state.remainderHeight)
        assertEquals(9, h.state.totalScales)
        assertFalse(h.state.staggerNeeded)
        assertFalse(h.state.oversize)
        assertEquals(FieldMark.READY, h.lastMark)
        assertEquals(FieldStage.Ready, h.stage)
    }

    @Test
    fun `remainder below half diameter needs no stagger`() {
        val h = host()
        layout(h, 100, 90, 30)
        assertEquals(3, h.state.perRow)
        assertEquals(10, h.state.remainderWidth)
        assertFalse(h.state.staggerNeeded)
        assertEquals(FieldMark.READY, h.lastMark)
    }

    @Test
    fun `remainder above half diameter needs stagger`() {
        val h = host()
        layout(h, 80, 90, 30)
        assertEquals(2, h.state.perRow)
        assertEquals(20, h.state.remainderWidth)
        assertTrue(h.state.staggerNeeded)
        assertEquals(FieldMark.STAGGER, h.lastMark)
        assertEquals("field-stagger-gap", h.lastHint)
        assertEquals(FieldStage.Ready, h.stage)
    }

    @Test
    fun `height remainder is tracked separately`() {
        val h = host()
        layout(h, 90, 100, 30)
        assertEquals(3, h.state.rows)
        assertEquals(10, h.state.remainderHeight)
        assertEquals(0, h.state.remainderWidth)
    }

    @Test
    fun `total scales equals per row times rows`() {
        val h = host()
        layout(h, 100, 100, 25)
        assertEquals(4, h.state.perRow)
        assertEquals(4, h.state.rows)
        assertEquals(16, h.state.totalScales)
    }

    @Test
    fun `zero diameter lands empty with diameter mark`() {
        val h = host()
        layout(h, 90, 90, 0)
        assertEquals(0, h.state.rows)
        assertEquals(FieldMark.DIAM_ZERO, h.lastMark)
        assertEquals("field-diam-zero", h.lastHint)
        assertEquals(FieldStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero width lands empty with body mark`() {
        val h = host()
        layout(h, 0, 90, 30)
        assertEquals(FieldMark.BODY_ZERO, h.lastMark)
        assertEquals("field-body-zero", h.lastHint)
        assertEquals(FieldStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero height lands empty with body mark`() {
        val h = host()
        layout(h, 90, 0, 30)
        assertEquals(FieldMark.BODY_ZERO, h.lastMark)
        assertEquals(FieldStage.Empty, h.stage)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        layout(h, -1, 90, 30)
        assertEquals(FieldMark.INVALID, h.lastMark)
        assertEquals(FieldStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        layout(h, 90, -2, 30)
        assertEquals(FieldStage.Failed, h.stage)
        assertEquals(FieldMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative diameter fails`() {
        val h = host()
        layout(h, 90, 90, -3)
        assertEquals(FieldStage.Failed, h.stage)
        assertEquals(FieldMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `diameter wider than body degrades horizontally`() {
        val h = host()
        layout(h, 10, 90, 30)
        assertEquals(0, h.state.perRow)
        assertEquals(3, h.state.rows)
        assertTrue(h.state.oversize)
        assertEquals(FieldMark.OVERSIZE, h.lastMark)
        assertEquals("field-oversize-scale", h.lastHint)
        assertEquals(FieldStage.Degraded, h.stage)
    }

    @Test
    fun `diameter taller than body degrades vertically`() {
        val h = host()
        layout(h, 90, 10, 30)
        assertEquals(3, h.state.perRow)
        assertEquals(0, h.state.rows)
        assertTrue(h.state.oversize)
        assertEquals(FieldStage.Degraded, h.stage)
    }

    @Test
    fun `remainder exactly half diameter does not stagger`() {
        val h = host()
        layout(h, 75, 90, 30)
        assertEquals(2, h.state.perRow)
        assertEquals(15, h.state.remainderWidth)
        assertFalse(h.state.staggerNeeded)
        assertEquals(FieldMark.READY, h.lastMark)
    }

    @Test
    fun `breakdown alternates stagger on odd rows`() {
        val h = host()
        layout(h, 80, 90, 30)
        assertEquals(3, h.state.rowBreakdown.size)
        assertFalse(h.state.rowBreakdown[0].staggered)
        assertTrue(h.state.rowBreakdown[1].staggered)
        assertFalse(h.state.rowBreakdown[2].staggered)
        assertEquals(2, h.state.rowBreakdown[1].scalesInRow)
        assertEquals(20, h.state.rowBreakdown[1].rowRemainder)
    }

    @Test
    fun `reset clears layout and restores empty`() {
        val h = host()
        layout(h, 90, 90, 30)
        h.dispatch(FieldEvent.Reset)
        assertEquals(0, h.state.rows)
        assertEquals(0, h.state.totalScales)
        assertEquals(FieldStage.Empty, h.stage)
        assertEquals(FieldMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        layout(h, 90, 90, 30)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(3, snap["rowTotal"])
        assertEquals(9, snap["scaleTotal"])
        assertEquals(0, snap["staggerCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `failed layout keeps previous valid result`() {
        val h = host()
        layout(h, 90, 90, 30)
        layout(h, -3, 90, 30)
        assertEquals(90, h.state.bodyWidth)
        assertEquals(3, h.state.perRow)
        assertEquals(FieldStage.Failed, h.stage)
    }
}
