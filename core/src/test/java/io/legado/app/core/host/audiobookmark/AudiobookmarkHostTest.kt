package io.legado.app.core.host.audiobookmark

import io.legado.app.core.host.audiobookmark.AudioBookmark
import io.legado.app.core.host.audiobookmark.BookmarkEvent
import io.legado.app.core.host.audiobookmark.BookmarkMark
import io.legado.app.core.host.audiobookmark.BookmarkStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 听书书签纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class AudiobookmarkHostTest {

    private fun host() = AudiobookmarkHost()

    private fun mark(id: String, chapter: String, pos: Long, at: Long = 0L) =
        AudioBookmark(id = id, chapterId = chapter, positionMs = pos, createdAtMs = at)

    @Test
    fun `initial state empty with zero threshold`() {
        val h = host()
        assertTrue(h.state.bookmarks.isEmpty())
        assertEquals(0L, h.state.thresholdMs)
        assertEquals(BookmarkStage.Empty, h.stage)
    }

    @Test
    fun `two distinct bookmarks stay ready`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 100L), mark("b", "ch1", 400L)), 100L))
        assertEquals(2, h.state.bookmarks.size)
        assertEquals(BookmarkStage.Ready, h.stage)
    }

    @Test
    fun `duplicate same chapter and position dedupes to one`() {
        val h = host()
        h.dispatch(BookmarkEvent.Add(mark("a", "ch1", 100L, at = 500L)))
        val result = h.dispatch(BookmarkEvent.Add(mark("b", "ch1", 100L, at = 600L)))
        assertEquals(1, result.bookmarks.size)
        assertEquals(1, h.stats.duplicateCount)
        assertEquals(BookmarkMark.DUPLICATE, h.lastMark)
    }

    @Test
    fun `duplicate keeps earlier created entry`() {
        val h = host()
        h.dispatch(BookmarkEvent.Add(mark("a", "ch1", 100L, at = 500L)))
        h.dispatch(BookmarkEvent.Add(mark("b", "ch1", 100L, at = 300L)))
        assertEquals(300L, h.state.bookmarks.first().createdAtMs)
        assertEquals("b", h.state.bookmarks.first().id)
    }

    @Test
    fun `nearby under threshold merges keeping earlier position`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 200L)), 100L))
        val result = h.dispatch(BookmarkEvent.Add(mark("b", "ch1", 250L)))
        assertEquals(1, result.bookmarks.size)
        assertEquals(200L, result.bookmarks.first().positionMs)
        assertEquals(1, h.stats.mergedCount)
        assertEquals(BookmarkMark.MERGED, h.lastMark)
        assertEquals(BookmarkStage.Degraded, h.stage)
    }

    @Test
    fun `nearby merge keeps newer entry when it sits earlier`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 250L)), 100L))
        h.dispatch(BookmarkEvent.Add(mark("b", "ch1", 200L)))
        assertEquals(200L, h.state.bookmarks.first().positionMs)
        assertEquals("b", h.state.bookmarks.first().id)
    }

    @Test
    fun `gap equal threshold does not merge`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 200L)), 100L))
        h.dispatch(BookmarkEvent.Add(mark("b", "ch1", 300L)))
        assertEquals(2, h.state.bookmarks.size)
        assertEquals(0, h.stats.mergedCount)
    }

    @Test
    fun `nearby position in different chapter does not merge`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 200L)), 100L))
        h.dispatch(BookmarkEvent.Add(mark("b", "ch2", 220L)))
        assertEquals(2, h.state.bookmarks.size)
        assertEquals(0, h.stats.mergedCount)
    }

    @Test
    fun `negative position fails and counts invalid`() {
        val h = host()
        h.dispatch(BookmarkEvent.Add(mark("a", "ch1", -10L)))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BookmarkStage.Failed, h.stage)
    }

    @Test
    fun `remove existing bookmark leaves empty`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 100L)), 100L))
        h.dispatch(BookmarkEvent.Remove("a"))
        assertTrue(h.state.bookmarks.isEmpty())
        assertEquals(BookmarkStage.Empty, h.stage)
    }

    @Test
    fun `remove missing id counts rejected`() {
        val h = host()
        h.dispatch(BookmarkEvent.Remove("nope"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BookmarkMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears bookmarks and restores empty`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 100L), mark("b", "ch1", 400L)), 100L))
        h.dispatch(BookmarkEvent.Reset)
        assertTrue(h.state.bookmarks.isEmpty())
        assertEquals(BookmarkStage.Empty, h.stage)
    }

    @Test
    fun `negative threshold fails with reason`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 100L)), -1L))
        assertEquals(BookmarkStage.Failed, h.stage)
        assertEquals("merge threshold must be non-negative", h.reason)
        assertEquals("negative-threshold", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `blank bookmark id fails with reason`() {
        val h = host()
        h.dispatch(BookmarkEvent.Add(mark("  ", "ch1", 100L)))
        assertEquals(BookmarkStage.Failed, h.stage)
        assertEquals("bookmark fields out of range", h.reason)
        assertEquals("invalid-bookmark", h.lastHint)
    }

    @Test
    fun `failed stage is not overwritten by later add`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(emptyList(), -1L))
        h.dispatch(BookmarkEvent.Add(mark("a", "ch1", 100L)))
        assertEquals(BookmarkStage.Failed, h.stage)
        assertEquals("merge threshold must be non-negative", h.reason)
    }

    @Test
    fun `snapshot records event total survivors and zero side counts`() {
        val h = host()
        h.dispatch(BookmarkEvent.DataReady(listOf(mark("a", "ch1", 100L), mark("b", "ch1", 400L)), 100L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(2, snap["survivorsCount"])
        assertEquals(0, snap["duplicateCount"])
        assertEquals(0, snap["mergedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
    }
}
