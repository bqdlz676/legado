package io.legado.app.core.host.numbrand

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烫印排版单测：逐条对照派单判据，断言总宽、起始 x、缩印字号均为具体值——
 * 改坏 advance 比例或版心反推公式即变红。
 */
class NumbrandHostTest {

    private fun host() = NumbrandHost()

    @Test
    fun `three digits size twenty total width and start x`() {
        val h = host()
        val s = h.layout(3, 20, 1L)
        assertEquals(12, s.digitWidth)
        assertEquals(36, s.totalWidth)
        assertEquals(204, s.startX)
        assertFalse(s.overPanel)
        assertEquals(BrandStage.Ready, h.stage())
    }

    @Test
    fun `one digit keeps full panel margin`() {
        val h = host()
        val s = h.layout(1, 20, 1L)
        assertEquals(12, s.totalWidth)
        assertEquals(228, s.startX)
        assertEquals(20, s.suggestedSize)
    }

    @Test
    fun `four digits size thirty fit inside panel`() {
        val h = host()
        val s = h.layout(4, 30, 1L)
        assertEquals(18, s.digitWidth)
        assertEquals(72, s.totalWidth)
        assertEquals(168, s.startX)
    }

    @Test
    fun `twenty digits over panel shrunk to size twenty`() {
        val h = host()
        val s = h.layout(20, 30, 1L)
        assertTrue(s.overPanel)
        assertEquals(20, s.suggestedSize)
        assertEquals(20, s.size)
        assertEquals(12, s.digitWidth)
        assertEquals(240, s.totalWidth)
        assertEquals(0, s.startX)
        assertEquals(BrandStage.Degraded, h.stage())
    }

    @Test
    fun `thirty digits shrink to size thirteen`() {
        val h = host()
        val s = h.layout(30, 30, 1L)
        assertEquals(13, s.suggestedSize)
        assertEquals(7, s.digitWidth)
        assertEquals(210, s.totalWidth)
        assertEquals(30, s.startX)
    }

    @Test
    fun `sixty digits fit below floor clamps to min size`() {
        val h = host()
        val s = h.layout(60, 30, 1L)
        assertEquals(10, s.suggestedSize)
        assertEquals(6, s.digitWidth)
        assertEquals(360, s.totalWidth)
        assertEquals(0, s.startX)
        assertTrue(s.overPanel)
    }

    @Test
    fun `eight digits size twenty ready`() {
        val h = host()
        val s = h.layout(8, 20, 1L)
        assertEquals(96, s.totalWidth)
        assertEquals(144, s.startX)
        assertEquals(BrandStage.Ready, h.stage())
    }

    @Test
    fun `size zero rejected as failed`() {
        val h = host()
        val s = h.layout(3, 0, 1L)
        assertEquals("font size invalid", s.reason)
        assertEquals(BrandStage.Failed, h.stage())
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative size rejected as failed`() {
        val h = host()
        h.layout(3, -4, 1L)
        assertEquals(BrandStage.Failed, h.stage())
    }

    @Test
    fun `zero digits rejected as empty`() {
        val h = host()
        val s = h.layout(0, 20, 1L)
        assertEquals("digit count empty", s.reason)
        assertEquals(BrandStage.Empty, h.stage())
        assertEquals(1L, h.stats().snapshot()["empty"])
    }

    @Test
    fun `negative digits rejected as empty`() {
        val h = host()
        h.layout(-2, 20, 1L)
        assertEquals(BrandStage.Empty, h.stage())
    }

    @Test
    fun `size ten accepted as floor valid`() {
        val h = host()
        val s = h.layout(3, 10, 1L)
        assertEquals(6, s.digitWidth)
        assertEquals(18, s.totalWidth)
        assertEquals(222, s.startX)
        assertEquals(BrandStage.Ready, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.layout(3, 20, 1L)
        h.accept(BrandEvent.Reset)
        assertEquals(BrandStage.Empty, h.stage())
    }

    @Test
    fun `stats count laid out shrunk invalid empty and stamp`() {
        val h = host()
        h.layout(3, 20, 1700000000001L)
        h.layout(20, 30, 1700000000002L)
        h.layout(3, 0, 1700000000003L)
        h.layout(0, 20, 1700000000004L)
        val snap = h.stats().snapshot()
        assertEquals(4L, snap["laidOut"])
        assertEquals(1L, snap["shrunk"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1L, snap["empty"])
        assertEquals(1700000000004L, snap["lastStamp"])
    }

    @Test
    fun `ready state carries empty reason`() {
        val h = host()
        val s = h.layout(5, 18, 1L)
        assertEquals("", s.reason)
        assertEquals(10, s.digitWidth)
        assertEquals(50, s.totalWidth)
        assertEquals(190, s.startX)
    }
}
