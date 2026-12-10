package io.legado.app.core.host.cutlabel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标签容字纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CutlabelHostTest {

    private fun host() = CutlabelHost()

    private fun fit(h: CutlabelHost, width: Int, height: Int, requested: Int, nowMs: Long = 0L) {
        h.dispatch(LabelEvent.Fit(tierWidth = width, fontHeight = height, requested = requested, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero capacity`() {
        val h = host()
        assertEquals(0, h.state.capacity)
        assertEquals(0, h.state.requested)
        assertTrue(!h.state.truncated)
        assertEquals(LabelStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `requested within capacity fits`() {
        val h = host()
        fit(h, 80, 10, 8)
        assertEquals(8, h.state.capacity)
        assertTrue(!h.state.truncated)
        assertEquals(10, h.state.suggestedFontHeight)
        assertEquals(LabelMark.READY, h.lastMark)
        assertEquals(LabelStage.Ready, h.stage)
    }

    @Test
    fun `capacity divides flooring remainder`() {
        val h = host()
        fit(h, 83, 10, 3)
        assertEquals(8, h.state.capacity)
        assertTrue(!h.state.truncated)
    }

    @Test
    fun `requested beyond capacity is truncated`() {
        val h = host()
        fit(h, 60, 10, 7)
        assertEquals(6, h.state.capacity)
        assertTrue(h.state.truncated)
        assertEquals(LabelMark.TRUNCATED, h.lastMark)
        assertEquals("label-truncated", h.lastHint)
        assertEquals(LabelStage.Degraded, h.stage)
    }

    @Test
    fun `suggested height floors at min font`() {
        val h = host()
        fit(h, 60, 10, 10)
        assertEquals(6, h.state.capacity)
        assertTrue(h.state.truncated)
        assertEquals(CutlabelHost.MIN_FONT, h.state.suggestedFontHeight)
    }

    @Test
    fun `zero width lands empty`() {
        val h = host()
        fit(h, 0, 10, 3)
        assertEquals(0, h.state.capacity)
        assertEquals(LabelMark.WIDTH_ZERO, h.lastMark)
        assertEquals("label-width-zero", h.lastHint)
        assertEquals(LabelStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero height lands empty`() {
        val h = host()
        fit(h, 60, 0, 3)
        assertEquals(0, h.state.capacity)
        assertEquals(LabelMark.HEIGHT_ZERO, h.lastMark)
        assertEquals("label-font-zero", h.lastHint)
        assertEquals(LabelStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative width fails`() {
        val h = host()
        fit(h, -1, 10, 3)
        assertEquals(LabelMark.INVALID, h.lastMark)
        assertEquals(LabelStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        fit(h, 60, -1, 3)
        assertEquals(LabelStage.Failed, h.stage)
        assertEquals(LabelMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative requested fails`() {
        val h = host()
        fit(h, 60, 10, -1)
        assertEquals(LabelStage.Failed, h.stage)
        assertEquals(LabelMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `requested zero never truncates`() {
        val h = host()
        fit(h, 60, 10, 0)
        assertEquals(6, h.state.capacity)
        assertTrue(!h.state.truncated)
        assertEquals(10, h.state.suggestedFontHeight)
        assertEquals(1, h.stats.fitCount)
        assertEquals(0, h.stats.truncatedCount)
    }

    @Test
    fun `suggested height never exceeds original`() {
        val h = host()
        fit(h, 100, 12, 20)
        assertTrue(h.state.truncated)
        assertTrue(h.state.suggestedFontHeight <= 12)
        assertEquals(8, h.state.suggestedFontHeight)
    }

    @Test
    fun `reset restores empty`() {
        val h = host()
        fit(h, 80, 10, 8)
        h.dispatch(LabelEvent.Reset)
        assertEquals(0, h.state.capacity)
        assertEquals(0, h.state.fontHeight)
        assertTrue(!h.state.truncated)
        assertEquals(LabelStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        fit(h, 60, 10, 3)
        fit(h, 60, 10, 7)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["fitCount"])
        assertEquals(1, snap["truncatedCount"])
        assertEquals(12, snap["capacityTotal"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `single char fits in narrow slot`() {
        val h = host()
        fit(h, 10, 10, 1)
        assertEquals(1, h.state.capacity)
        assertTrue(!h.state.truncated)
        assertEquals(LabelStage.Ready, h.stage)
    }

    @Test
    fun `failed fit keeps previous valid slot`() {
        val h = host()
        fit(h, 80, 10, 8)
        fit(h, -5, 10, 8)
        assertEquals(80, h.state.tierWidth)
        assertEquals(8, h.state.capacity)
        assertEquals(LabelStage.Failed, h.stage)
    }
}
