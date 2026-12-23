package io.legado.app.core.host.chapterprefetch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W565 章节预取调度单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯 JVM，org.junit 4；不引 kotlin.test，不触网络 / IO / 时钟。
 */
class PrefetchTest {

    private fun host(window: PrefetchWindow = defaultWindow()) = PrefetchHost(window)

    @Test
    fun `default window is behind one ahead three`() {
        val w = defaultWindow()
        assertEquals(1, w.behind)
        assertEquals(3, w.ahead)
    }

    @Test
    fun `next issues ahead count from current chapter`() {
        val h = host()
        val req = h.next(current = 5, total = 20)
        assertEquals(3, req.size)
        assertEquals(listOf(6, 7, 8), req.map { it.chapterIndex })
    }

    @Test
    fun `next priority rises near to far`() {
        val h = host()
        val req = h.next(current = 5, total = 20)
        assertEquals(listOf(1, 2, 3), req.map { it.priority })
        assertTrue(req.all { it.reason == PrefetchReason.Forward })
    }

    @Test
    fun `next at first chapter never yields negative index`() {
        val h = host()
        val req = h.next(current = 0, total = 20)
        assertTrue(req.all { it.chapterIndex >= 0 })
        assertEquals(listOf(1, 2, 3), req.map { it.chapterIndex })
    }

    @Test
    fun `next at last chapter truncates to empty`() {
        val h = host()
        val req = h.next(current = 19, total = 20)
        assertTrue(req.isEmpty())
    }

    @Test
    fun `next with total zero or negative returns empty`() {
        val h = host()
        assertTrue(h.next(current = 5, total = 0).isEmpty())
        assertTrue(h.next(current = 5, total = -3).isEmpty())
    }

    @Test
    fun `next with invalid current returns empty`() {
        val h = host()
        assertTrue(h.next(current = -1, total = 20).isEmpty())
        assertTrue(h.next(current = 20, total = 20).isEmpty())
    }

    @Test
    fun `around includes behind chapter with backward reason`() {
        val h = host()
        val req = h.around(current = 2, total = 20)
        val backward = req.filter { it.reason == PrefetchReason.Backward }
        assertEquals(listOf(1), backward.map { it.chapterIndex })
    }

    @Test
    fun `around splits forward and backward reasons`() {
        val h = host()
        val req = h.around(current = 5, total = 20)
        val forward = req.filter { it.reason == PrefetchReason.Forward }
        val backward = req.filter { it.reason == PrefetchReason.Backward }
        assertEquals(listOf(6, 7, 8), forward.map { it.chapterIndex })
        assertEquals(listOf(4), backward.map { it.chapterIndex })
    }

    @Test
    fun `around middle chapter count equals behind plus ahead`() {
        val h = host()
        val req = h.around(current = 10, total = 20)
        assertEquals(defaultWindow().behind + defaultWindow().ahead, req.size)
    }

    @Test
    fun `onJump rebuilds window at target with jump reason`() {
        val h = host()
        val req = h.onJump(from = 0, to = 10, total = 20)
        assertTrue(req.isNotEmpty())
        assertTrue(req.all { it.reason == PrefetchReason.Jump })
        assertEquals(listOf(11, 12, 13), req.filter { it.chapterIndex > 10 }.map { it.chapterIndex })
        assertEquals(listOf(9), req.filter { it.chapterIndex < 10 }.map { it.chapterIndex })
    }

    @Test
    fun `onJump priority all reset to zero`() {
        val h = host()
        val req = h.onJump(from = 3, to = 10, total = 20)
        assertTrue(req.isNotEmpty())
        assertTrue(req.all { it.priority == 0 })
    }

    @Test
    fun `onJump with invalid target returns empty`() {
        val h = host()
        assertTrue(h.onJump(from = 0, to = -1, total = 20).isEmpty())
        assertTrue(h.onJump(from = 0, to = 20, total = 20).isEmpty())
        assertTrue(h.onJump(from = 0, to = 5, total = 0).isEmpty())
    }

    @Test
    fun `setWindow clamps negative values to zero`() {
        val h = host()
        h.setWindow(PrefetchWindow(behind = -4, ahead = -2))
        assertTrue(h.next(current = 5, total = 20).isEmpty())
        assertTrue(h.around(current = 5, total = 20).isEmpty())
    }

    @Test
    fun `ahead above ten is capped at ten`() {
        val h = host()
        h.setWindow(PrefetchWindow(behind = 1, ahead = 20))
        val req = h.next(current = 0, total = 30)
        assertEquals(10, req.size)
        assertEquals((1..10).toList(), req.map { it.chapterIndex })
    }

    @Test
    fun `setWindow takes effect on subsequent next`() {
        val h = host()
        h.setWindow(PrefetchWindow(behind = 2, ahead = 2))
        val next = h.next(current = 5, total = 20)
        assertEquals(2, next.size)
        val around = h.around(current = 5, total = 20)
        assertEquals(4, around.size)
    }

    @Test
    fun `stats counters increment on bump skipped jump`() {
        val s = PrefetchStats()
        s.bump(3)
        s.skipped(1)
        s.jump(2)
        val snap = s.snapshot()
        assertEquals(3, snap.issued)
        assertEquals(1, snap.skipped)
        assertEquals(2, snap.jumps)
    }

    @Test
    fun `stats merge sums three counters`() {
        val a = PrefetchStats(issued = 2, skipped = 1, jumps = 1)
        val b = PrefetchStats(issued = 5, skipped = 3, jumps = 2)
        val merged = a.merge(b)
        assertEquals(7, merged.snapshot().issued)
        assertEquals(4, merged.snapshot().skipped)
        assertEquals(3, merged.snapshot().jumps)
        // 合并不改写原两组
        assertEquals(2, a.snapshot().issued)
        assertEquals(5, b.snapshot().issued)
    }

    @Test
    fun `stats empty snapshot is all zero`() {
        val snap = PrefetchStats.Empty.snapshot()
        assertEquals(0, snap.issued)
        assertEquals(0, snap.skipped)
        assertEquals(0, snap.jumps)
    }
}
