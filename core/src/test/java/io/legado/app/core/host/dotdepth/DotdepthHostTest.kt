package io.legado.app.core.host.dotdepth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压深凹陷单测：逐条对照派单判据，断言凹陷比、压穿标记、建议深与四态归类均为具体值——
 * 改坏 2/3 阈值或取整口径即变红。
 */
class DotdepthHostTest {

    private fun host() = DotdepthHost()

    @Test
    fun `ready depth has empty copy`() {
        val h = host()
        val s = h.gauge(30, 10, 100, 1L)
        assertEquals(DepthKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(DepthStage.Ready, h.stage())
    }

    @Test
    fun `ratio is depth over thickness percent`() {
        val h = host()
        val s = h.gauge(30, 10, 100, 1L)
        assertEquals(30, s.ratio)
    }

    @Test
    fun `ratio truncates toward zero`() {
        val h = host()
        val s = h.gauge(1, 10, 3, 1L)
        assertEquals(33, s.ratio)
    }

    @Test
    fun `depth above two thirds is pierced`() {
        val h = host()
        val s = h.gauge(67, 10, 100, 1L)
        assertTrue(s.pierced)
        assertEquals(DepthKind.Pierced, s.kind)
        assertEquals("dotdepth.pierced", s.copyKey)
        assertEquals(DepthStage.Degraded, h.stage())
    }

    @Test
    fun `depth at two thirds is not pierced`() {
        val h = host()
        val s = h.gauge(66, 10, 100, 1L)
        assertFalse(s.pierced)
        assertEquals(DepthKind.None, s.kind)
        assertEquals(DepthStage.Ready, h.stage())
    }

    @Test
    fun `suggested depth is two thirds of thickness`() {
        val h = host()
        val s = h.gauge(30, 10, 100, 1L)
        assertEquals(66, s.suggestedDepth)
    }

    @Test
    fun `zero depth returns no depth empty`() {
        val h = host()
        val s = h.gauge(0, 10, 100, 1L)
        assertEquals(DepthKind.Empty, s.kind)
        assertEquals("dotdepth.nodepth", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(DepthStage.Empty, h.stage())
    }

    @Test
    fun `zero thickness returns empty thickness key`() {
        val h = host()
        val s = h.gauge(30, 10, 0, 1L)
        assertEquals(DepthKind.Empty, s.kind)
        assertEquals("dotdepth.empty.thickness", s.copyKey)
        assertEquals(DepthStage.Empty, h.stage())
    }

    @Test
    fun `negative depth rejected`() {
        val h = host()
        val s = h.gauge(-1, 10, 100, 1L)
        assertEquals("depth parameter invalid", s.reason)
        assertEquals(DepthStage.Failed, h.stage())
        assertEquals(1, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative diameter rejected`() {
        val h = host()
        val s = h.gauge(30, -2, 100, 1L)
        assertEquals("depth parameter invalid", s.reason)
        assertEquals(DepthStage.Failed, h.stage())
    }

    @Test
    fun `negative thickness rejected`() {
        val h = host()
        val s = h.gauge(30, 10, -3, 1L)
        assertEquals("depth parameter invalid", s.reason)
        assertEquals(DepthStage.Failed, h.stage())
    }

    @Test
    fun `empty wins over pierced`() {
        val h = host()
        val s = h.gauge(0, 10, 100, 1L)
        assertEquals(DepthKind.Empty, s.kind)
        assertEquals("dotdepth.nodepth", s.copyKey)
    }

    @Test
    fun `invalid wins over empty`() {
        val h = host()
        val s = h.gauge(-1, 10, 0, 1L)
        assertEquals("depth parameter invalid", s.reason)
        assertEquals(DepthStage.Failed, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.gauge(30, 10, 100, 1L)
        h.accept(DepthEvent.Reset)
        assertEquals(DepthStage.Empty, h.stage())
    }

    @Test
    fun `ready again after bad input`() {
        val h = host()
        h.gauge(-1, 10, 100, 1L)
        val s = h.gauge(30, 10, 100, 1L)
        assertEquals(DepthKind.None, s.kind)
        assertEquals(DepthStage.Ready, h.stage())
    }

    @Test
    fun `stats counters and stamp concrete`() {
        val h = host()
        h.gauge(30, 10, 100, 1700000000001L)
        h.gauge(0, 10, 100, 1700000000002L)
        h.gauge(67, 10, 100, 1700000000003L)
        h.gauge(-1, 10, 100, 1700000000004L)
        val snap = h.stats().snapshot()
        assertEquals(4, snap["gauges"])
        assertEquals(1, snap["empty"])
        assertEquals(1, snap["pierced"])
        assertEquals(1, snap["invalid"])
        assertEquals(1700000000004L, snap["lastStamp"])
    }

    // 对账 · 复位只清轨迹，累计检查次数与最近时间戳保留。
    @Test
    fun `reset keeps cumulative stats`() {
        val h = host()
        h.gauge(30, 10, 100, 1700000000001L)
        h.accept(DepthEvent.Reset)
        val snap = h.stats().snapshot()
        assertEquals(1, snap["gauges"])
        assertEquals(1700000000001L, snap["lastStamp"])
    }

    // 对账 · 压穿件建议深按纸厚三分之二截断，凹陷比同步回查。
    @Test
    fun `pierced suggested depth and ratio`() {
        val h = host()
        val s = h.gauge(67, 10, 100, 1L)
        assertEquals(66, s.suggestedDepth)
        assertEquals(67, s.ratio)
    }
}
