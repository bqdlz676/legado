package io.legado.app.core.host.bookmarkmark

import io.legado.app.core.host.bookmarkmark.Bookmark
import io.legado.app.core.host.bookmarkmark.BookmarkMarkHost
import io.legado.app.core.host.bookmarkmark.MarkEvent
import io.legado.app.core.host.bookmarkmark.MarkMark
import io.legado.app.core.host.bookmarkmark.MarkStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签增删状态机单测：逐条对照派单 §4 判据，断言均为具体值——改坏行为即变红。
 */
class BookmarkMarkHostTest {

    private fun host() = BookmarkMarkHost()

    private fun bm(id: String, chapter: Int, offset: Int, note: String? = null) =
        Bookmark(id = id, chapterIndex = chapter, offset = offset, note = note)

    @Test
    fun `data ready settles ready with bookmarks kept`() {
        val h = host()
        h.dispatch(MarkEvent.DataReady(listOf(bm("b1", 0, 10, "注"))))
        assertEquals(MarkStage.Ready, h.stage)
        assertEquals(1, h.state.bookmarks.size)
        assertEquals(BookmarkMarkHost.DEFAULT_MAX, h.state.max)
    }

    @Test
    fun `default max is fifty`() {
        val h = host()
        assertEquals(50, BookmarkMarkHost.DEFAULT_MAX)
        assertEquals(50, h.state.max)
    }

    @Test
    fun `add rejected once limit reached`() {
        val h = host()
        val seed = (0 until 50).map { bm("s$it", it, 0) }
        h.dispatch(MarkEvent.DataReady(seed))
        h.dispatch(MarkEvent.Add(bm("overflow", 50, 0)))
        assertEquals(MarkMark.REJECTED, h.lastMark)
        assertEquals(50, h.state.bookmarks.size)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `same position repeat overwrites note and keeps one slot`() {
        val h = host()
        h.dispatch(MarkEvent.Add(bm("b1", 0, 10, "旧注")))
        h.dispatch(MarkEvent.Add(bm("b2", 0, 10, "新注")))
        assertEquals(1, h.state.bookmarks.size)
        assertEquals("b1", h.state.bookmarks.single().id)
        assertEquals("新注", h.state.bookmarks.single().note)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `remove missing id invalid no action`() {
        val h = host()
        h.dispatch(MarkEvent.DataReady(listOf(bm("b1", 0, 10))))
        h.dispatch(MarkEvent.Remove("ghost"))
        assertEquals(MarkMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.state.bookmarks.size)
    }

    @Test
    fun `remove existing id drops it`() {
        val h = host()
        h.dispatch(MarkEvent.DataReady(listOf(bm("b1", 0, 10), bm("b2", 1, 20))))
        h.dispatch(MarkEvent.Remove("b1"))
        assertEquals(1, h.state.bookmarks.size)
        assertEquals("b2", h.state.bookmarks.single().id)
    }

    @Test
    fun `sort by chapter index offset then id`() {
        val h = host()
        h.dispatch(MarkEvent.Add(bm("b1", 1, 2)))
        h.dispatch(MarkEvent.Add(bm("a1", 0, 5)))
        h.dispatch(MarkEvent.Add(bm("c1", 0, 6)))
        val order = h.state.bookmarks.map { it.id }
        assertEquals(listOf("a1", "c1", "b1"), order)
    }

    @Test
    fun `rename over length five hundred truncates and marks clamped`() {
        val h = host()
        h.dispatch(MarkEvent.DataReady(listOf(bm("b1", 0, 10))))
        val longNote = "字".repeat(BookmarkMarkHost.NOTE_MAX + 20)
        h.dispatch(MarkEvent.Rename("b1", longNote))
        assertEquals(MarkMark.CLAMPED, h.lastMark)
        assertEquals(BookmarkMarkHost.NOTE_MAX, h.state.bookmarks.single().note?.length)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rename null note clears note`() {
        val h = host()
        h.dispatch(MarkEvent.DataReady(listOf(bm("b1", 0, 10, "旧注"))))
        h.dispatch(MarkEvent.Rename("b1", null))
        assertNull(h.state.bookmarks.single().note)
        assertEquals(MarkMark.PLAIN, h.lastMark)
    }

    @Test
    fun `blank note equivalent to null`() {
        val h = host()
        h.dispatch(MarkEvent.DataReady(listOf(bm("b1", 0, 10, "旧注"))))
        h.dispatch(MarkEvent.Rename("b1", "   "))
        assertNull(h.state.bookmarks.single().note)
    }

    @Test
    fun `data ready merges duplicates and counts deduped degraded`() {
        val h = host()
        val raw = listOf(
            bm("b1", 0, 10, "首条"),
            bm("b2", 0, 10, "重复"),
            bm("b3", 2, 30),
        )
        h.dispatch(MarkEvent.DataReady(raw))
        assertEquals(MarkStage.Degraded, h.stage)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(2, h.state.bookmarks.size)
    }

    @Test
    fun `reset clears bookmarks and restores default max`() {
        val h = host()
        h.dispatch(MarkEvent.DataReady(listOf(bm("b1", 0, 10), bm("b2", 1, 20))))
        h.dispatch(MarkEvent.Reset)
        assertEquals(MarkStage.Empty, h.stage)
        assertTrue(h.state.bookmarks.isEmpty())
        assertEquals(BookmarkMarkHost.DEFAULT_MAX, h.state.max)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(MarkEvent.DataMissing("bookmarks offline"))
        assertEquals(MarkStage.Failed, h.stage)
        assertEquals("bookmarks offline", h.reason)
        assertEquals(MarkMark.INVALID, h.lastMark)
    }

    @Test
    fun `add at limit still allows overwrite of existing slot`() {
        val h = host()
        val seed = (0 until 50).map { bm("s$it", it, 0) }
        h.dispatch(MarkEvent.DataReady(seed))
        h.dispatch(MarkEvent.Add(bm("again", 7, 0, "补注")))
        assertEquals(50, h.state.bookmarks.size)
        assertEquals(1, h.stats.dedupedCount)
    }

    @Test
    fun `reset after failed clears reason empty stage and plain mark`() {
        val h = host()
        h.dispatch(MarkEvent.DataMissing("bookmarks offline"))
        h.dispatch(MarkEvent.Reset)
        assertEquals(MarkStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(MarkMark.PLAIN, h.lastMark)
        assertTrue(h.state.bookmarks.isEmpty())
    }
}
