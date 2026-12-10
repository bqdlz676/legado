package io.legado.app.core.host.reliefdot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 点阵压印单测：逐条对照派单判据，断言点总数、点间余量、缩点标记与四态归类均为具体值——
 * 改坏优先级或阈值口径即变红。
 */
class ReliefdotHostTest {

    private fun host() = ReliefdotHost()

    @Test
    fun `valid grid ready with empty copy`() {
        val h = host()
        val s = h.gauge(3, 4, 6, 1L)
        assertEquals(DotKind.None, s.kind)
        assertEquals("", s.copyKey)
        assertEquals("", s.suggestion)
        assertEquals(DotStage.Ready, h.stage())
    }

    @Test
    fun `total dots is rows times cols`() {
        val h = host()
        val s = h.gauge(5, 6, 6, 1L)
        assertEquals(30L, s.totalDots)
    }

    @Test
    fun `gap is pitch minus diameter`() {
        val h = host()
        val s = h.gauge(3, 4, 10, 1L)
        assertEquals(14, s.gapY)
        assertFalse(s.shrink)
    }

    @Test
    fun `gap equal two does not shrink`() {
        val h = host()
        val s = h.gauge(3, 4, 22, 1L)
        assertEquals(2, s.gapY)
        assertFalse(s.shrink)
        assertEquals(DotStage.Ready, h.stage())
    }

    @Test
    fun `gap below two shrinks`() {
        val h = host()
        val s = h.gauge(3, 4, 23, 1L)
        assertEquals(1, s.gapY)
        assertTrue(s.shrink)
        assertEquals(DotKind.Crowded, s.kind)
        assertEquals("relief.dot.shrink", s.copyKey)
        assertEquals(DotStage.Degraded, h.stage())
    }

    @Test
    fun `zero gap shrinks`() {
        val h = host()
        val s = h.gauge(3, 4, 24, 1L)
        assertEquals(0, s.gapY)
        assertTrue(s.shrink)
    }

    @Test
    fun `zero rows returns no grid copy key`() {
        val h = host()
        val s = h.gauge(0, 4, 6, 1L)
        assertEquals(DotKind.NoGrid, s.kind)
        assertEquals("relief.dot.nogrid", s.copyKey)
        assertTrue(s.suggestion.isNotEmpty())
        assertEquals(DotStage.Empty, h.stage())
    }

    @Test
    fun `zero cols returns no grid copy key`() {
        val h = host()
        val s = h.gauge(3, 0, 6, 1L)
        assertEquals(DotKind.NoGrid, s.kind)
        assertEquals("relief.dot.nogrid", s.copyKey)
        assertEquals(DotStage.Empty, h.stage())
    }

    @Test
    fun `zero diameter returns no dot copy key`() {
        val h = host()
        val s = h.gauge(3, 4, 0, 1L)
        assertEquals(DotKind.NoDot, s.kind)
        assertEquals("relief.dot.nodot", s.copyKey)
        assertEquals(DotStage.Degraded, h.stage())
    }

    @Test
    fun `negative rows rejected`() {
        val h = host()
        val s = h.gauge(-1, 4, 6, 1L)
        assertEquals("grid parameter invalid", s.reason)
        assertEquals(DotStage.Failed, h.stage())
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(1L, h.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative cols rejected`() {
        val h = host()
        val s = h.gauge(3, -2, 6, 1L)
        assertEquals("grid parameter invalid", s.reason)
        assertEquals(DotStage.Failed, h.stage())
    }

    @Test
    fun `negative diameter rejected`() {
        val h = host()
        val s = h.gauge(3, 4, -3, 1L)
        assertEquals("grid parameter invalid", s.reason)
        assertEquals(DotStage.Failed, h.stage())
    }

    @Test
    fun `no grid wins over crowded`() {
        val h = host()
        val s = h.gauge(0, 4, 23, 1L)
        assertEquals(DotKind.NoGrid, s.kind)
        assertEquals("relief.dot.nogrid", s.copyKey)
    }

    @Test
    fun `invalid wins over no grid`() {
        val h = host()
        val s = h.gauge(-1, 0, 6, 1L)
        assertEquals("grid parameter invalid", s.reason)
        assertEquals(DotStage.Failed, h.stage())
    }

    @Test
    fun `reset returns empty stage`() {
        val h = host()
        h.gauge(3, 4, 6, 1L)
        h.accept(DotEvent.Reset)
        assertEquals(DotStage.Empty, h.stage())
    }

    @Test
    fun `ready again after bad input`() {
        val h = host()
        h.gauge(-1, 4, 6, 1L)
        val s = h.gauge(2, 5, 8, 1L)
        assertEquals(DotKind.None, s.kind)
        assertEquals(DotStage.Ready, h.stage())
    }

    @Test
    fun `stats counters and stamp concrete`() {
        val h = host()
        h.gauge(3, 4, 6, 1700000000001L)
        h.gauge(0, 4, 6, 1700000000002L)
        h.gauge(3, 4, 0, 1700000000003L)
        h.gauge(3, 4, 23, 1700000000004L)
        h.gauge(-1, 4, 6, 1700000000005L)
        val snap = h.stats().snapshot()
        // snapshot 计数字段为 Long，期望值用 Long 字面量比较，值不变。
        assertEquals(5L, snap["gauges"])
        assertEquals(1L, snap["noGrid"])
        assertEquals(1L, snap["noDot"])
        assertEquals(1L, snap["crowded"])
        assertEquals(1L, snap["invalid"])
        assertEquals(1700000000005L, snap["lastStamp"])
    }
}
