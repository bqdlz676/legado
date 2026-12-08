package io.legado.app.core.host.dotfield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点阵版心单测：逐条对照派单判据，断言横纵点数、总点数、余量与四态归类均为具体值——
 * 改坏优先级或截断口径即变红。
 */
class DotfieldHostTest {

    private fun host() = DotfieldHost()

    @Test
    fun `ready grid has empty copy`() {
        val h = host()
        val s = h.gauge(120, 90, 30, 1L)
        assertEquals(FieldKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(FieldStage.Ready, h.stage())
    }

    @Test
    fun `cols is width divided by pitch`() {
        val h = host()
        val s = h.gauge(120, 90, 30, 1L)
        assertEquals(4, s.cols)
    }

    @Test
    fun `rows is height divided by pitch`() {
        val h = host()
        val s = h.gauge(120, 90, 30, 1L)
        assertEquals(3, s.rows)
    }

    @Test
    fun `total dots is cols times rows as long`() {
        val h = host()
        val s = h.gauge(150, 180, 30, 1L)
        assertEquals(30L, s.totalDots)
    }

    @Test
    fun `leftover width after truncation`() {
        val h = host()
        val s = h.gauge(125, 90, 30, 1L)
        assertEquals(4, s.cols)
        assertEquals(5, s.leftoverX)
    }

    @Test
    fun `leftover height after truncation`() {
        val h = host()
        val s = h.gauge(120, 95, 30, 1L)
        assertEquals(3, s.rows)
        assertEquals(5, s.leftoverY)
    }

    @Test
    fun `width below pitch is narrow degraded`() {
        val h = host()
        val s = h.gauge(20, 90, 30, 1L)
        assertEquals(0, s.cols)
        assertTrue(s.narrow)
        assertEquals(FieldKind.Narrow, s.kind)
        assertEquals("dotfield.narrow", s.copyKey)
        assertEquals(FieldStage.Degraded, h.stage())
    }

    @Test
    fun `height below pitch is narrow degraded`() {
        val h = host()
        val s = h.gauge(120, 20, 30, 1L)
        assertEquals(0, s.rows)
        assertTrue(s.narrow)
        assertEquals(FieldStage.Degraded, h.stage())
    }

    @Test
    fun `zero pitch returns empty pitch key`() {
        val h = host()
        val s = h.gauge(120, 90, 0, 1L)
        assertEquals(FieldKind.Empty, s.kind)
        assertEquals("dotfield.empty.pitch", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(FieldStage.Empty, h.stage())
    }

    @Test
    fun `zero width returns empty size key`() {
        val h = host()
        val s = h.gauge(0, 90, 30, 1L)
        assertEquals(FieldKind.Empty, s.kind)
        assertEquals("dotfield.empty.size", s.copyKey)
        assertEquals(FieldStage.Empty, h.stage())
    }

    @Test
    fun `zero height returns empty size key`() {
        val h = host()
        val s = h.gauge(120, 0, 30, 1L)
        assertEquals(FieldKind.Empty, s.kind)
        assertEquals("dotfield.empty.size", s.copyKey)
        assertEquals(FieldStage.Empty, h.stage())
    }

    @Test
    fun `negative width rejected`() {
        val h = host()
        val s = h.gauge(-1, 90, 30, 1L)
        assertEquals("field parameter invalid", s.reason)
        assertEquals(FieldStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative height rejected`() {
        val h = host()
        val s = h.gauge(120, -2, 30, 1L)
        assertEquals("field parameter invalid", s.reason)
        assertEquals(FieldStage.Failed, h.stage())
    }

    @Test
    fun `negative pitch rejected`() {
        val h = host()
        val s = h.gauge(120, 90, -3, 1L)
        assertEquals("field parameter invalid", s.reason)
        assertEquals(FieldStage.Failed, h.stage())
    }

    @Test
    fun `empty wins over narrow`() {
        val h = host()
        val s = h.gauge(20, 20, 0, 1L)
        assertEquals(FieldKind.Empty, s.kind)
        assertEquals("dotfield.empty.pitch", s.copyKey)
    }

    @Test
    fun `invalid wins over empty`() {
        val h = host()
        val s = h.gauge(-1, 0, 0, 1L)
        assertEquals("field parameter invalid", s.reason)
        assertEquals(FieldStage.Failed, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.gauge(120, 90, 30, 1L)
        h.accept(FieldEvent.Reset)
        assertEquals(FieldStage.Empty, h.stage())
    }

    @Test
    fun `ready again after bad input`() {
        val h = host()
        h.gauge(-1, 90, 30, 1L)
        val s = h.gauge(120, 90, 30, 1L)
        assertEquals(FieldKind.None, s.kind)
        assertEquals(FieldStage.Ready, h.stage())
    }

    @Test
    fun `stats counters and stamp concrete`() {
        val h = host()
        h.gauge(120, 90, 30, 1700000000001L)
        h.gauge(0, 90, 30, 1700000000002L)
        h.gauge(20, 90, 30, 1700000000003L)
        h.gauge(-1, 90, 30, 1700000000004L)
        val snap = h.stats().snapshot()
        // snapshot 返回 Map<String, Long>（DotfieldStats:30）
        assertEquals(4L, snap["gauges"])
        assertEquals(1L, snap["empty"])
        assertEquals(1L, snap["narrow"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1700000000004L, snap["lastStamp"])
    }

    // 对账 · 复位只清轨迹，累计检查次数与最近时间戳保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.gauge(120, 90, 30, 7L)
        h.accept(FieldEvent.Reset)
        val snap = h.stats().snapshot()
        assertEquals(1L, snap["gauges"])
        assertEquals(7L, snap["lastStamp"])
    }

    // 对账 · 横向不足一点时总点数为零，不足一点计数进统计。
    @Test
    fun `narrow total dots zero and narrow count`() {
        val h = host()
        val s = h.gauge(20, 90, 30, 1L)
        assertEquals(0L, s.totalDots)
        assertEquals(1L, h.stats().snapshot()["narrow"])
    }
}
