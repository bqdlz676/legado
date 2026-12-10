package io.legado.app.core.host.trimblank

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 裁边空态单测：断言三种空态文案键、命中原因、建议与统计具体值。
 */
class TrimblankHostTest {

    private fun host() = TrimblankHost()

    @Test
    fun `ready parameters report ready key and message`() {
        val h = host()
        val r = h.probe(800, 1200, 60, 24, 100L)
        assertEquals(TrimBlankStage.Ready, h.stage())
        assertEquals("trim.ready", r.key)
        assertEquals("ok", r.reason)
        assertEquals("裁边参数正常。", r.message)
        assertEquals("保持当前裁边与圆角设置。", r.suggestion)
        assertEquals(100L, r.nowMs)
    }

    @Test
    fun `zero page width reports empty zero page`() {
        val h = host()
        val r = h.probe(0, 1200, 60, 24, 10L)
        assertEquals(TrimBlankStage.Empty, h.stage())
        assertEquals("trim.blank.zero_page", r.key)
        assertEquals("zeroPage", r.reason)
    }

    @Test
    fun `zero page height reports empty zero page`() {
        val h = host()
        val r = h.probe(800, 0, 60, 24, 10L)
        assertEquals(TrimBlankStage.Empty, h.stage())
        assertEquals("trim.blank.zero_page", r.key)
        assertEquals("zeroPage", r.reason)
    }

    @Test
    fun `oversize trim degrades as trim oversize`() {
        val h = host()
        val r = h.probe(200, 400, 100, 24, 10L)
        assertEquals(TrimBlankStage.Degraded, h.stage())
        assertEquals("trim.blank.trim_oversize", r.key)
        assertEquals("trimOversize", r.reason)
    }

    @Test
    fun `trim exactly half short side still counts oversize`() {
        val h = host()
        val r = h.probe(200, 400, 100, 0, 10L)
        assertEquals(TrimBlankStage.Degraded, h.stage())
        assertEquals("trimOversize", r.reason)
        assertEquals("减小裁边宽度，或加大页面尺寸。", r.suggestion)
    }

    @Test
    fun `radius beyond half short side degrades as corner overflow`() {
        val h = host()
        val r = h.probe(400, 400, 40, 201, 10L)
        assertEquals(TrimBlankStage.Degraded, h.stage())
        assertEquals("trim.blank.corner_overflow", r.key)
        assertEquals("cornerOverflow", r.reason)
    }

    @Test
    fun `negative page width reports failed illegal`() {
        val h = host()
        val r = h.probe(-1, 1200, 60, 24, 10L)
        assertEquals(TrimBlankStage.Failed, h.stage())
        assertEquals("trim.blank.illegal", r.key)
        assertEquals("illegal", r.reason)
    }

    @Test
    fun `negative page height reports failed illegal`() {
        val h = host()
        val r = h.probe(800, -4, 60, 24, 10L)
        assertEquals(TrimBlankStage.Failed, h.stage())
        assertEquals("illegal", r.reason)
    }

    @Test
    fun `negative trim reports failed illegal`() {
        val h = host()
        val r = h.probe(800, 1200, -7, 24, 10L)
        assertEquals(TrimBlankStage.Failed, h.stage())
        assertEquals("trim.blank.illegal", r.key)
    }

    @Test
    fun `negative radius reports failed illegal`() {
        val h = host()
        val r = h.probe(800, 1200, 60, -9, 10L)
        assertEquals(TrimBlankStage.Failed, h.stage())
        assertEquals("illegal", r.reason)
    }

    @Test
    fun `radius equal to half short side stays ready`() {
        val h = host()
        val r = h.probe(400, 400, 40, 200, 10L)
        assertEquals(TrimBlankStage.Ready, h.stage())
        assertEquals("ok", r.reason)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.probe(800, 1200, 60, 24, 1L)
        h.probe(200, 400, 100, 24, 2L)
        h.probe(0, 1200, 60, 24, 3L)
        h.probe(-1, 1200, 60, 24, 4L)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(4L, snap["events"])
        assertEquals(1L, snap["ready"])
        assertEquals(1L, snap["degraded"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["failed"])
    }

    @Test
    fun `stats subtotal zero page trim oversize corner overflow illegal`() {
        val h = host()
        h.probe(0, 1200, 60, 24, 1L)
        h.probe(200, 400, 100, 24, 2L)
        h.probe(400, 400, 40, 201, 3L)
        h.probe(-1, 1200, 60, 24, 4L)
        val snap = h.stats().snapshot()
        // snapshot 为 Map<String, Long>，断言对齐 Long 字面量（值不变）。
        assertEquals(1L, snap["zeroPage"])
        assertEquals(1L, snap["trimOversize"])
        assertEquals(1L, snap["cornerOverflow"])
        assertEquals(1L, snap["illegal"])
    }

    @Test
    fun `reset returns empty stage and blank state`() {
        val h = host()
        h.probe(800, 1200, 60, 24, 100L)
        h.accept(TrimBlankEvent.Reset)
        assertEquals(TrimBlankStage.Empty, h.stage())
        assertEquals("", h.state().key)
        assertEquals("", h.state().message)
    }

    @Test
    fun `accept probe event routes to probe`() {
        val h = host()
        val event = TrimBlankEvent.Probe(800, 1200, 60, 24, 7L)
        val r = h.accept(event)
        assertEquals(TrimBlankStage.Ready, h.stage())
        assertEquals("trim.ready", r.key)
        assertEquals(7L, r.nowMs)
    }

    @Test
    fun `zero page carries concrete message and suggestion`() {
        val h = host()
        val r = h.probe(0, 1200, 60, 24, 10L)
        assertEquals("页面尺寸为 0，无法裁边。", r.message)
        assertEquals("检查源页宽高，或更换排版尺寸。", r.suggestion)
    }

    @Test
    fun `corner overflow carries concrete suggestion`() {
        val h = host()
        val r = h.probe(400, 400, 40, 201, 10L)
        assertEquals("圆角半径超出页面边界。", r.message)
        assertEquals("把圆角半径收到半短边以内。", r.suggestion)
    }
}
