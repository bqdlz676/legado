package io.legado.app.core.host.pagestack

import io.legado.app.core.host.pagestack.PagestackEvent
import io.legado.app.core.host.pagestack.PagestackHost
import io.legado.app.core.host.pagestack.PagestackMark
import io.legado.app.core.host.pagestack.PagestackStage
import io.legado.app.core.host.pagestack.PagestackStats
import io.legado.app.core.host.pagestack.StackPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页堆状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PagestackHostTest {

    private fun hostWith(vararg pages: StackPage): PagestackHost {
        val h = PagestackHost()
        h.dispatch(PagestackEvent.DataReady(pages.toList()))
        return h
    }

    @Test
    fun `fresh host starts empty with zero depth and no pages`() {
        val h = PagestackHost()
        assertEquals(PagestackStage.Empty, h.stage)
        assertEquals(0, h.state.depth)
        assertTrue(h.state.pages.isEmpty())
    }

    @Test
    fun `clean data ready lands ready and keeps order`() {
        val h = hostWith(StackPage(0, "首页"), StackPage(1, "章一"), StackPage(2, "章二"))
        assertEquals(PagestackStage.Ready, h.stage)
        assertEquals(3, h.state.pages.size)
        assertEquals("首页", h.state.pages[0].title)
        assertEquals(2, h.state.pages[2].slot)
        assertEquals(3, h.state.depth)
    }

    @Test
    fun `blank title falls back to unnamed page and counts filled`() {
        val h = hostWith(StackPage(0, "   "), StackPage(1, "正文"))
        assertEquals("未命名页", h.state.pages[0].title)
        assertEquals(1, h.stats.filledCount)
        assertEquals(PagestackStage.Degraded, h.stage)
        assertEquals(PagestackMark.FILLED, h.lastMark)
    }

    @Test
    fun `duplicate slot keeps later page and counts overwrite`() {
        val h = hostWith(StackPage(3, "旧页"), StackPage(3, "新页"))
        assertEquals(1, h.state.pages.size)
        assertEquals("新页", h.state.pages[0].title)
        assertEquals(1, h.stats.overwriteCount)
        assertEquals(PagestackMark.OVERWRITE, h.lastMark)
        assertEquals(PagestackStage.Degraded, h.stage)
    }

    @Test
    fun `stack beyond six evicts oldest and counts evicted`() {
        val pages = (0 until 8).map { StackPage(it, "页$it") }
        val h = PagestackHost()
        h.dispatch(PagestackEvent.DataReady(pages))
        assertEquals(6, h.state.pages.size)
        assertEquals(2, h.stats.evictedCount)
        assertEquals("页2", h.state.pages[0].title)
        assertEquals(PagestackMark.EVICTED, h.lastMark)
    }

    @Test
    fun `depth beyond six clamps and counts clamped`() {
        val pages = (0 until 10).map { StackPage(it, "页$it") }
        val h = PagestackHost()
        h.dispatch(PagestackEvent.DataReady(pages))
        assertEquals(6, h.state.depth)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `pop on empty stack is rejected`() {
        val h = PagestackHost()
        h.dispatch(PagestackEvent.Pop)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(PagestackMark.REJECTED, h.lastMark)
        assertTrue(h.state.pages.isEmpty())
    }

    @Test
    fun `pop nonempty removes top and lowers depth`() {
        val h = hostWith(StackPage(0, "甲"), StackPage(1, "乙"), StackPage(2, "丙"))
        h.dispatch(PagestackEvent.Pop)
        assertEquals(2, h.state.pages.size)
        assertEquals("乙", h.state.pages[1].title)
        assertEquals(2, h.state.depth)
        assertEquals(PagestackMark.PLAIN, h.lastMark)
    }

    @Test
    fun `push appends next slot and increments depth`() {
        val h = hostWith(StackPage(0, "甲"), StackPage(1, "乙"))
        h.dispatch(PagestackEvent.Push("丙"))
        assertEquals(3, h.state.pages.size)
        assertEquals(2, h.state.pages[2].slot)
        assertEquals("丙", h.state.pages[2].title)
        assertEquals(3, h.state.depth)
    }

    @Test
    fun `push blank title fills fallback and degrades`() {
        val h = hostWith(StackPage(0, "甲"))
        h.dispatch(PagestackEvent.Push(""))
        assertEquals("未命名页", h.state.pages[1].title)
        assertEquals(1, h.stats.filledCount)
        assertEquals(PagestackStage.Degraded, h.stage)
    }

    @Test
    fun `push beyond capacity evicts oldest`() {
        val h = hostWith(StackPage(0, "甲"), StackPage(1, "乙"), StackPage(2, "丙"),
            StackPage(3, "丁"), StackPage(4, "戊"), StackPage(5, "己"))
        h.dispatch(PagestackEvent.Push("庚"))
        assertEquals(6, h.state.pages.size)
        assertEquals("乙", h.state.pages[0].title)
        assertEquals(1, h.stats.evictedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = hostWith(StackPage(0, "甲"), StackPage(1, ""))
        h.dispatch(PagestackEvent.Reset)
        assertEquals(PagestackStage.Empty, h.stage)
        assertTrue(h.state.pages.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(1, h.stats.filledCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(StackPage(0, ""), StackPage(0, "覆盖"))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["filledCount"])
        assertEquals(1, snap["overwriteCount"])
        val emptySnap = PagestackStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertFalse(emptySnap.containsKey("ghostKey"))
    }

    @Test
    fun `ready and rejected leave reason null`() {
        val ready = hostWith(StackPage(0, "甲"), StackPage(1, "乙"))
        assertEquals(null, ready.reason)

        val rejected = PagestackHost()
        rejected.dispatch(PagestackEvent.Pop)
        assertEquals(PagestackMark.REJECTED, rejected.lastMark)
        assertEquals(null, rejected.reason)
    }

    @Test
    fun `push overflow marks evicted`() {
        val h = hostWith(StackPage(0, "甲"), StackPage(1, "乙"), StackPage(2, "丙"),
            StackPage(3, "丁"), StackPage(4, "戊"), StackPage(5, "己"))
        h.dispatch(PagestackEvent.Push("庚"))
        assertEquals(PagestackMark.EVICTED, h.lastMark)
        assertEquals(1, h.stats.evictedCount)
    }
}
