package io.legado.app.core.host.trimcorner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 圆角裁边单测：断言圆角增量、弧段总数、直角退化标志与统计具体值。
 */
class TrimcornerHostTest {

    private fun host() = TrimcornerHost()

    @Test
    fun `ready radius computes increment and four corner segments`() {
        val h = host()
        val r = h.probe(400, 600, 24, 100L)
        assertEquals(TrimCornerStage.Ready, h.stage())
        assertEquals(24, r.radius)
        assertEquals(24, r.increment)
        assertEquals(12, r.arcSegments)
        assertFalse(r.degenerates)
        assertEquals("ok", r.reason)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `tiny radius still keeps one segment per corner`() {
        val h = host()
        val r = h.probe(400, 600, 4, 10L)
        assertEquals(TrimCornerStage.Ready, h.stage())
        assertEquals(4, r.increment)
        assertEquals(4, r.arcSegments)
        assertFalse(r.degenerates)
    }

    @Test
    fun `zero radius degenerates to right angle`() {
        val h = host()
        val r = h.probe(400, 600, 0, 10L)
        assertEquals(TrimCornerStage.Degraded, h.stage())
        assertEquals(0, r.radius)
        assertEquals(0, r.increment)
        assertEquals(0, r.arcSegments)
        assertTrue(r.degenerates)
        assertEquals("rightAngle", r.reason)
    }

    @Test
    fun `radius beyond half short side clamps and marks overflow`() {
        val h = host()
        val r = h.probe(100, 400, 80, 10L)
        assertEquals(TrimCornerStage.Degraded, h.stage())
        assertEquals(50, r.radius)
        assertEquals(50, r.increment)
        assertEquals(24, r.arcSegments)
        assertEquals("overflow", r.reason)
    }

    @Test
    fun `overflow clamp uses half short side on square page`() {
        val h = host()
        val r = h.probe(120, 120, 100, 10L)
        assertEquals(TrimCornerStage.Degraded, h.stage())
        assertEquals(60, r.radius)
        // 弧段：perCorner=radius/8 整除，segments=perCorner×4（主件 126-128、SEGMENT_DIVISOR=8）；60/8=7×4=28。
        assertEquals(28, r.arcSegments)
        assertEquals("overflow", r.reason)
    }

    @Test
    fun `negative page width reports failed`() {
        val h = host()
        val r = h.probe(-2, 600, 24, 10L)
        assertEquals(TrimCornerStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative page height reports failed`() {
        val h = host()
        val r = h.probe(400, -5, 24, 10L)
        assertEquals(TrimCornerStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `negative radius reports failed`() {
        val h = host()
        val r = h.probe(400, 600, -9, 10L)
        assertEquals(TrimCornerStage.Failed, h.stage())
        assertEquals("negative", r.reason)
    }

    @Test
    fun `zero page width reports empty`() {
        val h = host()
        val r = h.probe(0, 600, 24, 10L)
        assertEquals(TrimCornerStage.Empty, h.stage())
        assertEquals("zeroPage", r.reason)
        assertEquals(0, r.arcSegments)
    }

    @Test
    fun `zero page height reports empty`() {
        val h = host()
        val r = h.probe(400, 0, 24, 10L)
        assertEquals(TrimCornerStage.Empty, h.stage())
        assertEquals("zeroPage", r.reason)
    }

    @Test
    fun `radius equal to half short side stays ready`() {
        val h = host()
        val r = h.probe(200, 200, 100, 10L)
        assertEquals(TrimCornerStage.Ready, h.stage())
        assertEquals(100, r.radius)
        assertEquals(48, r.arcSegments)
        assertEquals("ok", r.reason)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.probe(400, 600, 24, 1L)
        h.probe(100, 400, 80, 2L)
        h.probe(0, 600, 24, 3L)
        h.probe(-2, 600, 24, 4L)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
    }

    @Test
    fun `stats subtotal right angle overflow negative input zero page`() {
        val h = host()
        h.probe(400, 600, 0, 1L)
        h.probe(100, 400, 80, 2L)
        h.probe(-2, 600, 24, 3L)
        h.probe(0, 600, 24, 4L)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(1L, snap["rightAngle"])
        assertEquals(1L, snap["overflow"])
        assertEquals(1L, snap["negativeInput"])
        assertEquals(1L, snap["zeroPage"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe(400, 600, 24, 100L)
        h.accept(TrimCornerEvent.Reset)
        assertEquals(TrimCornerStage.Empty, h.stage())
        // reset 回 blankState，默认 reason=REASON_OK="ok"（主件 118、132、139）。
        assertEquals("ok", h.state().reason)
        assertEquals(0, h.state().radius)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = TrimCornerEvent.Probe(400, 600, 24, 7L)
        val r = h.accept(event)
        assertEquals(TrimCornerStage.Ready, h.stage())
        assertEquals("ok", r.reason)
        assertEquals(7L, r.nowMs)
    }

    @Test
    fun `increment always mirrors radius on ready`() {
        val h = host()
        val r = h.probe(640, 960, 40, 5L)
        assertEquals(40, r.radius)
        assertEquals(40, r.increment)
        assertEquals(20, r.arcSegments)
    }
}
