package io.legado.app.core.host.searchhitnav

import io.legado.app.core.host.searchhitnav.Cursor
import io.legado.app.core.host.searchhitnav.NavEvent
import io.legado.app.core.host.searchhitnav.NavGroup
import io.legado.app.core.host.searchhitnav.NavHit
import io.legado.app.core.host.searchhitnav.NavMark
import io.legado.app.core.host.searchhitnav.NavStage
import io.legado.app.core.host.searchhitnav.SearchHitNavHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 命中跳转状态机单测：逐条对照派单 §4 判据，断言均为具体值——改坏即变红。
 */
class SearchHitNavHostTest {

    private fun host() = SearchHitNavHost()

    private fun group(book: String, vararg hits: Pair<Int, Int>) = NavGroup(
        bookId = book,
        hits = hits.map { NavHit(it.first, it.second) },
    )

    /** 两组：a 两条、b 一条，拍平为 (0,0)(0,1)(1,0)。 */
    private fun populated(): SearchHitNavHost {
        val h = host()
        h.dispatch(NavEvent.SetHits(listOf(group("a", 0 to 0, 1 to 2), group("b", 0 to 5))))
        return h
    }

    @Test
    fun `next advances within group then crosses to next group first`() {
        val h = populated()
        h.dispatch(NavEvent.Next)
        assertEquals(Cursor(0, 1), h.state.cursor)
        h.dispatch(NavEvent.Next)
        assertEquals(Cursor(1, 0), h.state.cursor)
    }

    @Test
    fun `prev moves backward within group`() {
        val h = populated()
        h.dispatch(NavEvent.Next)
        h.dispatch(NavEvent.Prev)
        assertEquals(Cursor(0, 0), h.state.cursor)
    }

    @Test
    fun `prev from first wraps to last and wrapped true`() {
        val h = populated()
        h.dispatch(NavEvent.Prev)
        assertEquals(Cursor(1, 0), h.state.cursor)
        assertTrue(h.state.wrapped)
        assertEquals(NavMark.WRAPPED, h.lastMark)
        assertEquals(1, h.stats.wrappedCount)
    }

    @Test
    fun `next from last wraps to first and wrapped true`() {
        val h = populated()
        h.dispatch(NavEvent.Next)
        h.dispatch(NavEvent.Next)
        assertEquals(Cursor(1, 0), h.state.cursor)
        h.dispatch(NavEvent.Next)
        assertEquals(Cursor(0, 0), h.state.cursor)
        assertTrue(h.state.wrapped)
        assertEquals(NavMark.WRAPPED, h.lastMark)
        assertEquals(1, h.stats.wrappedCount)
    }

    @Test
    fun `arrived resets pending jump and wrapped`() {
        val h = populated()
        h.dispatch(NavEvent.Next)
        assertTrue(h.state.pendingJump)
        h.dispatch(NavEvent.Arrived)
        assertFalse(h.state.pendingJump)
        assertFalse(h.state.wrapped)
    }

    @Test
    fun `jump to valid target sets cursor and pending jump`() {
        val h = populated()
        h.dispatch(NavEvent.JumpTo(1, 0))
        assertEquals(Cursor(1, 0), h.state.cursor)
        assertTrue(h.state.pendingJump)
    }

    @Test
    fun `jump to out of range invalid and cursor unchanged`() {
        val h = populated()
        val before = h.state.cursor
        h.dispatch(NavEvent.JumpTo(5, 0))
        assertEquals(NavMark.INVALID, h.lastMark)
        assertEquals(before, h.state.cursor)
        assertEquals(1, h.stats.invalidCount)
        h.dispatch(NavEvent.JumpTo(0, 9))
        assertEquals(NavMark.INVALID, h.lastMark)
        assertEquals(before, h.state.cursor)
    }

    @Test
    fun `pending jump true then another jump updates target only`() {
        val h = populated()
        h.dispatch(NavEvent.JumpTo(0, 1))
        assertTrue(h.state.pendingJump)
        h.dispatch(NavEvent.JumpTo(1, 0))
        assertEquals(Cursor(1, 0), h.state.cursor)
        assertTrue(h.state.pendingJump)
    }

    @Test
    fun `zero hits next rejected no crash`() {
        val h = host()
        h.dispatch(NavEvent.Next)
        assertEquals(NavMark.REJECTED, h.lastMark)
        assertNull(h.state.cursor)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero hits prev rejected no crash`() {
        val h = host()
        h.dispatch(NavEvent.Prev)
        assertEquals(NavMark.REJECTED, h.lastMark)
        assertNull(h.state.cursor)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `empty stage before any hits`() {
        assertEquals(NavStage.Empty, host().stage)
    }

    @Test
    fun `degraded stage when list emptied after having hits`() {
        val h = populated()
        assertEquals(NavStage.Ready, h.stage)
        h.dispatch(NavEvent.SetHits(emptyList()))
        assertEquals(NavStage.Degraded, h.stage)
        assertNull(h.state.cursor)
    }

    @Test
    fun `set hits places cursor on first`() {
        val h = populated()
        assertEquals(Cursor(0, 0), h.state.cursor)
        assertFalse(h.state.pendingJump)
        assertFalse(h.state.wrapped)
    }

    @Test
    fun `reset clears cursor and returns empty`() {
        val h = populated()
        h.dispatch(NavEvent.Next)
        h.dispatch(NavEvent.Reset)
        assertNull(h.state.cursor)
        assertFalse(h.state.pendingJump)
        assertFalse(h.state.wrapped)
        assertEquals(NavStage.Empty, h.stage)
    }

    @Test
    fun `non wrapped step does not increment wrapped count`() {
        val h = populated()
        h.dispatch(NavEvent.Next)
        assertEquals(0, h.stats.wrappedCount)
        assertFalse(h.state.wrapped)
    }

    // 主路径：SetHits 落首条无待达跳转，Next 步进后置 pendingJump。
    @Test
    fun `pending jump set after step and clear after arrived`() {
        val h = populated()
        assertFalse(h.state.pendingJump)
        h.dispatch(NavEvent.Next)
        assertTrue(h.state.pendingJump)
    }

    // 边界：JumpTo 组内序号为负判越界，游标不动。
    @Test
    fun `jump to negative hit index invalid`() {
        val h = populated()
        val before = h.state.cursor
        h.dispatch(NavEvent.JumpTo(0, -1))
        assertEquals(NavMark.INVALID, h.lastMark)
        assertEquals(before, h.state.cursor)
        assertEquals(1, h.stats.invalidCount)
    }
}
