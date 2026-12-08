package io.legado.app.core.host.trimedge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 裁边几何单测：逐条对照派单判据，断言版心坐标、四边留白、过窄标志与统计具体值。
 */
class TrimedgeHostTest {

    private fun host() = TrimedgeHost()

    @Test
    fun `ready geometry returns content rect and four margins`() {
        val h = host()
        val r = h.probe(800, 1200, 60, 100L)
        assertEquals(TrimEdgeStage.Ready, h.stage())
        assertEquals(TrimEdgeRect(60, 60, 740, 1140), r.rect)
        assertEquals(60, r.marginLeft)
        assertEquals(60, r.marginTop)
        assertEquals(60, r.marginRight)
        assertEquals(60, r.marginBottom)
        assertEquals(680, r.contentWidth)
        assertEquals(1080, r.contentHeight)
        assertFalse(r.tooNarrow)
        assertEquals("ok", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `content width exactly 200 stays ready`() {
        val h = host()
        val r = h.probe(320, 600, 60, 10L)
        assertEquals(TrimEdgeStage.Ready, h.stage())
        assertEquals(200, r.contentWidth)
        assertFalse(r.tooNarrow)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `content width 199 degrades as narrow`() {
        val h = host()
        val r = h.probe(319, 600, 60, 10L)
        assertEquals(TrimEdgeStage.Degraded, h.stage())
        assertEquals(199, r.contentWidth)
        assertTrue(r.tooNarrow)
        assertEquals("narrow", r.reason)
    }

    @Test
    fun `zero page width reports empty zero page`() {
        val h = host()
        val r = h.probe(0, 1200, 60, 10L)
        assertEquals(TrimEdgeStage.Empty, h.stage())
        assertEquals("zeroPage", r.reason)
        assertEquals(0, r.contentWidth)
    }

    @Test
    fun `zero page height reports empty zero page`() {
        val h = host()
        val r = h.probe(800, 0, 60, 10L)
        assertEquals(TrimEdgeStage.Empty, h.stage())
        assertEquals("zeroPage", r.reason)
    }

    @Test
    fun `negative page width reports failed`() {
        val h = host()
        val r = h.probe(-1, 1200, 60, 10L)
        assertEquals(TrimEdgeStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative page height reports failed`() {
        val h = host()
        val r = h.probe(800, -4, 60, 10L)
        assertEquals(TrimEdgeStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative trim reports failed`() {
        val h = host()
        val r = h.probe(800, 1200, -7, 10L)
        assertEquals(TrimEdgeStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `trim eats width degrades as overflow`() {
        val h = host()
        val r = h.probe(100, 400, 60, 10L)
        assertEquals(TrimEdgeStage.Degraded, h.stage())
        assertEquals(-20, r.contentWidth)
        assertTrue(r.tooNarrow)
        assertEquals("overflow", r.reason)
        assertEquals(TrimEdgeRect(0, 0, 0, 0), r.rect)
    }

    @Test
    fun `trim eats height degrades as overflow`() {
        val h = host()
        val r = h.probe(400, 100, 60, 10L)
        assertEquals(TrimEdgeStage.Degraded, h.stage())
        assertEquals(-20, r.contentHeight)
        assertEquals("overflow", r.reason)
    }

    @Test
    fun `ready margins all equal trim width`() {
        val h = host()
        val r = h.probe(640, 960, 32, 1L)
        assertEquals(32, r.marginLeft)
        assertEquals(32, r.marginTop)
        assertEquals(32, r.marginRight)
        assertEquals(32, r.marginBottom)
        assertEquals(576, r.contentWidth)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.probe(800, 1200, 60, 1L)
        h.probe(100, 400, 60, 2L)
        h.probe(0, 1200, 60, 3L)
        h.probe(-1, 1200, 60, 4L)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
    }

    @Test
    fun `stats subtotal narrow zero page overflow negative input`() {
        val h = host()
        h.probe(319, 600, 60, 1L)
        h.probe(0, 1200, 60, 2L)
        h.probe(100, 400, 60, 3L)
        h.probe(-3, 1200, 60, 4L)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(1L, snap["narrow"])
        assertEquals(1L, snap["zeroPage"])
        assertEquals(1L, snap["overflow"])
        assertEquals(1L, snap["negativeInput"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe(800, 1200, 60, 100L)
        h.accept(TrimEdgeEvent.Reset)
        assertEquals(TrimEdgeStage.Empty, h.stage())
        // reset 回 blankState，默认 reason=REASON_OK="ok"（主件 155、168、175）。
        assertEquals("ok", h.state().reason)
        assertEquals(0, h.state().contentWidth)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = TrimEdgeEvent.Probe(800, 1200, 60, 7L)
        val r = h.accept(event)
        assertEquals(TrimEdgeStage.Ready, h.stage())
        assertEquals("ok", r.reason)
        assertEquals(7L, r.nowMs)
    }

    @Test
    fun `zero trim keeps full page rect`() {
        val h = host()
        val r = h.probe(480, 720, 0, 5L)
        assertEquals(TrimEdgeStage.Ready, h.stage())
        assertEquals(TrimEdgeRect(0, 0, 480, 720), r.rect)
        assertEquals(0, r.marginLeft)
        assertEquals(480, r.contentWidth)
        assertFalse(r.tooNarrow)
    }

    @Test
    fun `narrow boundary at 200 reports false flag`() {
        val h = host()
        val r = h.probe(400, 400, 100, 9L)
        assertEquals(200, r.contentWidth)
        assertFalse(r.tooNarrow)
        assertEquals(TrimEdgeStage.Ready, h.stage())
    }
}
