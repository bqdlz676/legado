package io.legado.app.core.host.dicnote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 查词笔记归档单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DicnoteHostTest {

    private fun host() = DicnoteHost()

    @Test
    fun `new archive enters ready state with count one`() {
        val h = host()
        val state = h.archive("学而", "bookA", "ch1", 1000L)
        val ready = state as DicnoteState.Ready
        val entry = ready.entries.single()
        assertEquals("学而", entry.word)
        assertEquals(1, entry.count)
        assertEquals(1000L, entry.firstSeenMs)
        assertEquals(1000L, entry.lastSeenMs)
    }

    @Test
    fun `duplicate same book and chapter merges count and refreshes last seen`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        val state = h.archive("学而", "bookA", "ch1", 3000L)
        val degraded = state as DicnoteState.Degraded
        val entry = degraded.entries.single()
        assertEquals(2, entry.count)
        assertEquals(1000L, entry.firstSeenMs)
        assertEquals(3000L, entry.lastSeenMs)
        assertEquals(1, degraded.merges)
    }

    @Test
    fun `same word different book stays separate`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("学而", "bookB", "ch1", 2000L)
        assertEquals(2, h.list("bookA", null).size + h.list("bookB", null).size)
    }

    @Test
    fun `same word same book different chapter stays separate`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("学而", "bookA", "ch2", 2000L)
        assertEquals(2, h.list("bookA", null).size)
    }

    @Test
    fun `list filters by book`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("之", "bookB", "ch1", 2000L)
        assertEquals(listOf("学而"), h.list("bookA", null).map { it.word })
    }

    @Test
    fun `list filters by chapter when given`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("时习", "bookA", "ch2", 2000L)
        assertEquals(listOf("学而"), h.list("bookA", "ch1").map { it.word })
    }

    @Test
    fun `list null chapter includes every chapter`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("时习", "bookA", "ch2", 2000L)
        assertEquals(2, h.list("bookA", null).size)
    }

    @Test
    fun `list ordered by last seen descending`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("时习", "bookA", "ch1", 2000L)
        assertEquals(listOf("时习", "学而"), h.list("bookA", null).map { it.word })
    }

    @Test
    fun `same last seen tie broken by word ascending`() {
        val h = host()
        h.archive("beta", "bookA", "ch1", 1000L)
        h.archive("alpha", "bookA", "ch1", 1000L)
        assertEquals(listOf("alpha", "beta"), h.list("bookA", null).map { it.word })
    }

    @Test
    fun `blank word fails with reason`() {
        val h = host()
        val state = h.archive("  ", "bookA", "ch1", 1000L)
        val failed = state as DicnoteState.Failed
        assertTrue(failed.reason.isNotEmpty())
        assertEquals(DicnoteStage.Failed, h.stage())
    }

    @Test
    fun `blank book id fails`() {
        val h = host()
        val state = h.archive("学而", "", "ch1", 1000L)
        assertTrue(state is DicnoteState.Failed)
    }

    @Test
    fun `blank chapter id means whole book and stays valid`() {
        val h = host()
        val state = h.archive("学而", "bookA", "", 1000L)
        val ready = state as DicnoteState.Ready
        assertEquals("", ready.entries.single().chapterId)
    }

    @Test
    fun `stats accumulate archives entries and merges`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("学而", "bookA", "ch1", 2000L)
        h.archive("时习", "bookA", "ch1", 3000L)
        val snap = h.stats().snapshot()
        assertEquals(3, snap.archives)
        assertEquals(2, snap.entries)
        assertEquals(1, snap.merges)
    }

    @Test
    fun `initial state is empty`() {
        val h = host()
        assertTrue(h.state() is DicnoteState.Empty)
        assertEquals(DicnoteStage.Empty, h.stage())
    }

    @Test
    fun `stats merge sums every field`() {
        val a = DicnoteStats.Empty.bumpArchive().bumpEntries(2).bumpMerge()
        val b = DicnoteStats.Empty.bumpArchive().bumpEntries(1)
        val merged = a.merge(b)
        assertEquals(DicnoteSnapshot(archives = 2, entries = 3, merges = 1), merged.snapshot())
    }

    @Test
    fun `third merge keeps first seen and bumps count`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("学而", "bookA", "ch1", 2000L)
        val state = h.archive("学而", "bookA", "ch1", 5000L)
        val degraded = state as DicnoteState.Degraded
        val entry = degraded.entries.single()
        assertEquals(3, entry.count)
        assertEquals(1000L, entry.firstSeenMs)
        assertEquals(5000L, entry.lastSeenMs)
        assertEquals(2, degraded.merges)
    }

    @Test
    fun `stage mirrors degraded state`() {
        val h = host()
        h.archive("学而", "bookA", "ch1", 1000L)
        h.archive("学而", "bookA", "ch1", 2000L)
        assertEquals(DicnoteStage.Degraded, h.stage())
    }

    @Test
    fun `stats bumps produce immutable counters`() {
        val s = DicnoteStats.Empty.bumpArchive().bumpEntries(4).bumpMerge()
        assertEquals(DicnoteSnapshot(archives = 1, entries = 4, merges = 1), s.snapshot())
    }
}
