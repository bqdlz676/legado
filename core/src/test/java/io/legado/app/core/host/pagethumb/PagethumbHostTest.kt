package io.legado.app.core.host.pagethumb

import io.legado.app.core.host.pagethumb.PagethumbEvent
import io.legado.app.core.host.pagethumb.PagethumbHost
import io.legado.app.core.host.pagethumb.PagethumbStats
import io.legado.app.core.host.pagethumb.ThumbMark
import io.legado.app.core.host.pagethumb.ThumbRole
import io.legado.app.core.host.pagethumb.ThumbStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页脊缩略状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class PagethumbHostTest {

    private fun hostWithTotal(n: Int): PagethumbHost {
        val h = PagethumbHost()
        h.dispatch(PagethumbEvent.SetTotal(n))
        return h
    }

    @Test
    fun `set total lands ready with current one`() {
        val h = hostWithTotal(24)
        assertEquals(ThumbStage.Ready, h.stage)
        assertEquals(24, h.state.total)
        assertEquals(1, h.state.current)
        assertTrue(h.state.marks.isEmpty())
    }

    @Test
    fun `set total below one empties the shelf`() {
        val h = hostWithTotal(0)
        assertEquals(ThumbStage.Empty, h.stage)
        assertEquals(0, h.state.total)
    }

    @Test
    fun `move to rejected when no book`() {
        val h = PagethumbHost()
        h.dispatch(PagethumbEvent.MoveTo(5))
        assertEquals(ThumbStage.Empty, h.stage)
        assertEquals(1, h.state.current)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ThumbRole.REJECTED, h.lastMark)
    }

    @Test
    fun `move to in range sets current`() {
        val h = hostWithTotal(24)
        h.dispatch(PagethumbEvent.MoveTo(12))
        assertEquals(12, h.state.current)
        assertEquals(ThumbRole.PLAIN, h.lastMark)
        assertEquals(ThumbStage.Ready, h.stage)
    }

    @Test
    fun `move to below one clamps to first page`() {
        val h = hostWithTotal(24)
        h.dispatch(PagethumbEvent.MoveTo(-3))
        assertEquals(1, h.state.current)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ThumbRole.CLAMPED, h.lastMark)
        assertEquals(ThumbStage.Degraded, h.stage)
    }

    @Test
    fun `move to above total clamps to last page`() {
        val h = hostWithTotal(24)
        h.dispatch(PagethumbEvent.MoveTo(99))
        assertEquals(24, h.state.current)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `data ready drops out of bound pages`() {
        val h = hostWithTotal(10)
        h.dispatch(PagethumbEvent.DataReady(listOf(ThumbMark(3, "BOOKMARK"), ThumbMark(12, "NOTE"), ThumbMark(0, "NOTE"))))
        assertEquals(1, h.state.marks.size)
        assertEquals(3, h.state.marks.first().page)
        assertEquals(2, h.stats.droppedCount)
        assertEquals(ThumbRole.DROPPED, h.lastMark)
        assertEquals(ThumbStage.Degraded, h.stage)
    }

    @Test
    fun `invalid kind falls back to bookmark`() {
        val h = hostWithTotal(10)
        h.dispatch(PagethumbEvent.DataReady(listOf(ThumbMark(4, "QUOTE"))))
        assertEquals("BOOKMARK", h.state.marks.first().kind)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ThumbRole.INVALID, h.lastMark)
    }

    @Test
    fun `duplicate page dedupes keeping first`() {
        val h = hostWithTotal(10)
        h.dispatch(PagethumbEvent.DataReady(listOf(ThumbMark(4, "NOTE"), ThumbMark(4, "BOOKMARK"))))
        assertEquals(1, h.state.marks.size)
        assertEquals("NOTE", h.state.marks.first().kind)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(ThumbRole.DEDUPED, h.lastMark)
    }

    @Test
    fun `marks sorted ascending stable`() {
        val h = hostWithTotal(10)
        h.dispatch(PagethumbEvent.DataReady(listOf(ThumbMark(5, "NOTE"), ThumbMark(2, "BOOKMARK"), ThumbMark(1, "NOTE"))))
        assertEquals(listOf(1, 2, 5), h.state.marks.map { it.page })
    }

    @Test
    fun `note kind preserved`() {
        val h = hostWithTotal(10)
        h.dispatch(PagethumbEvent.DataReady(listOf(ThumbMark(7, "NOTE"))))
        assertEquals("NOTE", h.state.marks.first().kind)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `data ready on empty book drops everything`() {
        val h = PagethumbHost()
        h.dispatch(PagethumbEvent.DataReady(listOf(ThumbMark(3, "NOTE"))))
        assertTrue(h.state.marks.isEmpty())
        assertEquals(1, h.stats.droppedCount)
        assertEquals(ThumbStage.Empty, h.stage)
    }

    @Test
    fun `shrinking total drops stale marks`() {
        val h = hostWithTotal(10)
        h.dispatch(PagethumbEvent.DataReady(listOf(ThumbMark(3, "NOTE"), ThumbMark(9, "BOOKMARK"))))
        h.dispatch(PagethumbEvent.SetTotal(5))
        assertEquals(listOf(3), h.state.marks.map { it.page })
        assertEquals(1, h.stats.droppedCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = hostWithTotal(24)
        h.dispatch(PagethumbEvent.MoveTo(8))
        h.dispatch(PagethumbEvent.Reset)
        assertEquals(ThumbStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertTrue(h.state.marks.isEmpty())
    }

    @Test
    fun `stats snapshot carries counters and empty baseline zeros`() {
        val h = hostWithTotal(10)
        h.dispatch(PagethumbEvent.DataReady(listOf(ThumbMark(4, "QUOTE"), ThumbMark(4, "NOTE"), ThumbMark(12, "NOTE"))))
        val snap = h.stats.snapshot()
        // eventTotal 按 dispatch 事件计（PagethumbHost.kt L67）：SetTotal 与 DataReady 各一，共 2。
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["droppedCount"])
        val emptySnap = PagethumbStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `ready and rejected leave reason null`() {
        val ready = hostWithTotal(24)
        assertEquals(null, ready.reason)

        val rejected = PagethumbHost()
        rejected.dispatch(PagethumbEvent.MoveTo(5))
        assertEquals(ThumbRole.REJECTED, rejected.lastMark)
        assertEquals(null, rejected.reason)
    }

    @Test
    fun `shrinking total clamps current and marks clamped`() {
        val h = hostWithTotal(24)
        h.dispatch(PagethumbEvent.MoveTo(8))
        h.dispatch(PagethumbEvent.SetTotal(5))
        assertEquals(5, h.state.current)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ThumbRole.CLAMPED, h.lastMark)
    }
}
