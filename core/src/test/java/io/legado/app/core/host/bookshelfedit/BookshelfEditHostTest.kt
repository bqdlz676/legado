package io.legado.app.core.host.bookshelfedit

import io.legado.app.core.host.bookshelfedit.BookshelfEditHost
import io.legado.app.core.host.bookshelfedit.BookshelfEditStats
import io.legado.app.core.host.bookshelfedit.EditMark
import io.legado.app.core.host.bookshelfedit.EditMode
import io.legado.app.core.host.bookshelfedit.EditStage
import io.legado.app.core.host.bookshelfedit.ShelfEditEvent
import io.legado.app.core.host.bookshelfedit.ShelfRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架批量编辑状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BookshelfEditHostTest {

    private fun row(id: String) = ShelfRow(id = id, title = id, groupId = null)

    private fun host(vararg ids: String) = BookshelfEditHost(ids.map { row(it) })

    @Test
    fun `fresh empty shelf starts in empty stage none mode`() {
        val h = BookshelfEditHost()
        assertEquals(EditStage.Empty, h.stage)
        assertEquals(EditMode.NONE, h.state.mode)
        assertTrue(h.state.selected.isEmpty())
    }

    @Test
    fun `fresh non empty shelf ready none mode`() {
        val h = host("a", "b")
        assertEquals(EditStage.Ready, h.stage)
        assertEquals(EditMode.NONE, h.state.mode)
    }

    @Test
    fun `enter select moves into select mode`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.EnterSelect)
        assertEquals(EditMode.SELECT, h.state.mode)
    }

    @Test
    fun `toggle in none mode rejected`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EditMark.REJECTED, h.lastMark)
        assertEquals("NOT_EDITING", h.lastHint)
        assertTrue(h.state.selected.isEmpty())
    }

    @Test
    fun `toggle adds then removes selection`() {
        val h = host("a", "b")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        assertTrue(h.state.selected.contains("a"))
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        assertTrue(h.state.selected.isEmpty())
    }

    @Test
    fun `toggle unknown row rejected`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("UNKNOWN_ROW", h.lastHint)
    }

    @Test
    fun `select all under limit selects every row`() {
        val h = host("a", "b", "c")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.SelectAll)
        assertEquals(setOf("a", "b", "c"), h.state.selected)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `select all capped at limit overflow clamped and degrades`() {
        val ids = (1..520).map { "r$it" }
        val h = BookshelfEditHost(ids.map { row(it) })
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.SelectAll)
        assertEquals(BookshelfEditHost.SELECT_ALL_LIMIT, h.state.selected.size)
        assertEquals(20, h.stats.clampedCount)
        assertEquals(EditMark.CLAMPED, h.lastMark)
        assertEquals(EditStage.Degraded, h.stage)
    }

    @Test
    fun `clear select empties selection keeping mode`() {
        val h = host("a", "b")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        h.dispatch(ShelfEditEvent.ClearSelect)
        assertTrue(h.state.selected.isEmpty())
        assertEquals(EditMode.SELECT, h.state.mode)
    }

    @Test
    fun `begin move without selection rejected stays select`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.BeginMove("g1"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("EMPTY_SELECTION", h.lastHint)
        assertEquals(EditMode.SELECT, h.state.mode)
        assertNull(h.state.targetGroup)
    }

    @Test
    fun `begin move with selection enters move mode`() {
        val h = host("a", "b")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        h.dispatch(ShelfEditEvent.BeginMove("g1"))
        assertEquals(EditMode.MOVE, h.state.mode)
        assertEquals("g1", h.state.targetGroup)
    }

    @Test
    fun `commit move with empty selection rejected stays move`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        h.dispatch(ShelfEditEvent.BeginMove("g1"))
        h.dispatch(ShelfEditEvent.ClearSelect)
        h.dispatch(ShelfEditEvent.CommitMove)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("EMPTY_SELECTION", h.lastHint)
        assertEquals(EditMode.MOVE, h.state.mode)
    }

    @Test
    fun `commit move success produces ops clears selection and back to none`() {
        val h = host("a", "b")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        h.dispatch(ShelfEditEvent.ToggleSelect("b"))
        h.dispatch(ShelfEditEvent.BeginMove("g1"))
        h.dispatch(ShelfEditEvent.CommitMove)
        assertEquals(EditMode.NONE, h.state.mode)
        assertTrue(h.state.selected.isEmpty())
        assertNull(h.state.targetGroup)
        assertEquals(listOf("a" to "g1", "b" to "g1"), h.state.moveOps)
        assertEquals("MOVED", h.lastHint)
    }

    @Test
    fun `exit edit clears selection and returns none`() {
        val h = host("a", "b")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        h.dispatch(ShelfEditEvent.ExitEdit)
        assertEquals(EditMode.NONE, h.state.mode)
        assertTrue(h.state.selected.isEmpty())
        assertNull(h.state.targetGroup)
    }

    @Test
    fun `commit outside move mode rejected`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.CommitMove)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("BAD_MODE", h.lastHint)
        assertEquals(EditMode.NONE, h.state.mode)
    }

    @Test
    fun `select all in none mode rejected`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.SelectAll)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("NOT_EDITING", h.lastHint)
    }

    @Test
    fun `blank target group rejected`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        h.dispatch(ShelfEditEvent.BeginMove("   "))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("BAD_GROUP", h.lastHint)
        assertEquals(EditMode.SELECT, h.state.mode)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.EnterSelect)
        val snap: Map<String, Int> = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["mergedCount"])
        assertEquals(BookshelfEditStats.Empty.eventTotal, 0)
        assertNull(h.reason)
    }

    @Test
    fun `clean select run counters`() {
        val h = host("a", "b")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(EditStage.Ready, h.stage)
        assertEquals(setOf("a"), h.state.selected)
    }

    @Test
    fun `rejected count accumulates across rejected events`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("ghost"))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals("UNKNOWN_ROW", h.lastHint)
    }

    @Test
    fun `enter select on empty shelf rejected and stays empty`() {
        val h = BookshelfEditHost()
        h.dispatch(ShelfEditEvent.EnterSelect)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("EMPTY_SHELF", h.lastHint)
        assertEquals(EditStage.Empty, h.stage)
        assertEquals(EditMode.NONE, h.state.mode)
    }

    @Test
    fun `select all exactly at limit clamps nothing`() {
        val ids = (1..500).map { "r$it" }
        val h = BookshelfEditHost(ids.map { row(it) })
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.SelectAll)
        assertEquals(500, h.state.selected.size)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(EditStage.Ready, h.stage)
    }

    @Test
    fun `exit edit retains accumulated counters`() {
        val h = host("a")
        h.dispatch(ShelfEditEvent.EnterSelect)
        h.dispatch(ShelfEditEvent.ToggleSelect("a"))
        h.dispatch(ShelfEditEvent.ExitEdit)
        assertEquals(3, h.stats.eventTotal)
        assertTrue(h.state.selected.isEmpty())
        assertEquals(EditMode.NONE, h.state.mode)
    }
}
