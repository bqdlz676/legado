package io.legado.app.core.host.jumpmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度书签单测：逐条对照派单判据，断言均为具体值——改坏稳定键、可读文本
 * 或钳位口径即变红。
 */
class JumpmarkHostTest {

    private fun host() = JumpmarkHost()

    @Test
    fun `normal chapter and percent produce stable key and text`() {
        val h = host()
        val s = h.generate(7, 42, 1700000000000L)
        assertEquals("ch0007-p042", s.stableKey)
        assertEquals("第7章 · 42%", s.locationText)
        assertEquals(MarkStage.Ready, h.stage())
    }

    @Test
    fun `percent zero boundary kept`() {
        val h = host()
        val s = h.generate(1, 0, 1L)
        assertEquals(0, s.percent)
        // PERCENT_PAD=3（JumpmarkHost.kt L97），页码 0 补三位为 p000。
        assertEquals("ch0001-p000", s.stableKey)
        assertEquals(MarkStage.Ready, h.stage())
    }

    @Test
    fun `percent hundred boundary kept`() {
        val h = host()
        val s = h.generate(12, 100, 1L)
        assertEquals(100, s.percent)
        assertEquals("ch0012-p100", s.stableKey)
        assertEquals(MarkStage.Ready, h.stage())
    }

    @Test
    fun `negative percent clamped to zero and degraded`() {
        val h = host()
        val s = h.generate(3, -5, 1L)
        assertEquals(0, s.percent)
        // PERCENT_PAD=3（JumpmarkHost.kt L97），夹紧到 0 的页码补三位为 p000。
        assertEquals("ch0003-p000", s.stableKey)
        assertEquals(MarkStage.Degraded, h.stage())
        assertEquals(1L, h.stats().snapshot()["clamped"])
    }

    @Test
    fun `percent over hundred clamped to hundred`() {
        val h = host()
        val s = h.generate(3, 120, 1L)
        assertEquals(100, s.percent)
        assertEquals("ch0003-p100", s.stableKey)
        assertEquals(MarkStage.Degraded, h.stage())
    }

    @Test
    fun `chapter zero rejected as failed`() {
        val h = host()
        val s = h.generate(0, 50, 1L)
        assertEquals("chapter invalid", s.reason)
        assertEquals("", s.stableKey)
        assertEquals(MarkStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative chapter rejected as failed`() {
        val h = host()
        h.generate(-3, 50, 1L)
        assertEquals(MarkStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.generate(5, 20, 1L)
        h.accept(MarkEvent.Reset)
        assertEquals(MarkStage.Empty, h.stage())
    }

    @Test
    fun `stats count generated and record stamp`() {
        val h = host()
        h.generate(2, 10, 1700000000001L)
        h.generate(2, 30, 1700000000002L)
        val snap = h.stats().snapshot()
        assertEquals(2L, snap["generated"])
        assertEquals(1700000000002L, snap["lastStamp"])
    }

    @Test
    fun `single chapter padded to four digits`() {
        val h = host()
        val s = h.generate(1, 8, 1L)
        assertEquals("ch0001-p008", s.stableKey)
    }

    @Test
    fun `later generate overwrites previous snapshot`() {
        val h = host()
        h.generate(1, 10, 1L)
        val s = h.generate(9, 90, 2L)
        assertEquals(9, s.chapter)
        assertEquals(90, s.percent)
        assertEquals("ch0009-p090", s.stableKey)
    }

    @Test
    fun `clamp does not alter chapter`() {
        val h = host()
        val s = h.generate(4, -40, 1L)
        assertEquals(4, s.chapter)
        assertEquals(0, s.percent)
    }

    @Test
    fun `invalid state cleared after reset`() {
        val h = host()
        h.generate(-1, 10, 1L)
        h.accept(MarkEvent.Reset)
        assertEquals(MarkStage.Empty, h.stage())
        assertTrue(h.state().stableKey.isEmpty())
    }

    @Test
    fun `reset keeps accumulated generated invalid and clamped counts`() {
        val h = host()
        h.generate(5, 20, 1L)
        h.generate(-1, 10, 2L)
        h.accept(MarkEvent.Reset)
        val snap = h.stats().snapshot()
        assertEquals(2L, snap["generated"])
        assertEquals(1L, snap["invalid"])
    }

    @Test
    fun `two clamps accumulate clamped count`() {
        val h = host()
        h.generate(3, -5, 1L)
        h.generate(4, 120, 2L)
        assertEquals(2L, h.stats().snapshot()["clamped"])
    }

    @Test
    fun `fresh host stats all zero`() {
        val snap = host().stats().snapshot()
        assertEquals(0L, snap["generated"])
        assertEquals(0L, snap["invalid"])
        assertEquals(0L, snap["clamped"])
    }
}
