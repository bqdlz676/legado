package io.legado.app.core.host.noteflorilegium

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** noteflorilegium 选集生成纯 JVM 单测；断言均为具体值。 */
class NoteflorilegiumHostTest {

    private fun entry(
        id: String,
        book: String,
        chapter: String,
        atMs: Long,
        weight: Int,
        text: String = "摘注",
    ) = FlorilegiumEntry(id, book, chapter, atMs, text, weight)

    private fun seededHost(entries: List<FlorilegiumEntry>): NoteflorilegiumHost {
        val host = NoteflorilegiumHost()
        host.accept(FlorilegiumEvent.DataReady(entries))
        return host
    }

    @Test
    fun `compile produces three tiers`() {
        val host = seededHost(
            listOf(
                entry("n1", "bookA", "ch1", 0L, 5),
                entry("n2", "bookB", "ch1", NoteflorilegiumHost.DAY_MS, 4),
            ),
        )
        val result = host.accept(FlorilegiumEvent.Compile(2, 2, 2))
        assertEquals(FlorilegiumMark.Ok, result.mark)
        assertEquals(listOf("n1", "n2"), result.selection.byBook.map { it.id })
        assertEquals(2, result.selection.byChapter.size)
        assertEquals(2, result.selection.byTime.size)
        assertEquals(FlorilegiumStage.Ready, host.stage())
    }

    @Test
    fun `over cap group truncates by weight`() {
        val host = seededHost(
            listOf(
                entry("n1", "b1", "c1", 0L, 5),
                entry("n2", "b1", "c1", 0L, 9),
                entry("n3", "b1", "c1", 0L, 7),
            ),
        )
        val result = host.accept(FlorilegiumEvent.Compile(2, 2, 2))
        assertEquals(listOf("n2", "n3"), result.selection.byBook.map { it.id })
        assertEquals(FlorilegiumMark.Capped, result.mark)
    }

    @Test
    fun `tie weight prefers newer timestamp`() {
        val host = seededHost(listOf(entry("n1", "b1", "c1", 100L, 5), entry("n2", "b1", "c1", 300L, 5)))
        val result = host.accept(FlorilegiumEvent.Compile(1, 1, 1))
        assertEquals("n2", result.selection.byBook.first().id)
    }

    @Test
    fun `chapter tier truncates per chapter`() {
        val host = seededHost(
            listOf(
                entry("n1", "b1", "chA", 0L, 5),
                entry("n2", "b1", "chA", 0L, 6),
                entry("n3", "b1", "chB", 0L, 4),
            ),
        )
        val result = host.accept(FlorilegiumEvent.Compile(3, 1, 3))
        assertEquals(listOf("n2", "n3"), result.selection.byChapter.map { it.id })
    }

    @Test
    fun `time tier truncates within same day`() {
        val day = NoteflorilegiumHost.DAY_MS
        val host = seededHost(
            listOf(
                entry("n1", "b1", "c1", day, 3),
                entry("n2", "b1", "c1", day + 100L, 8),
                entry("n3", "b1", "c1", day + 200L, 6),
            ),
        )
        val result = host.accept(FlorilegiumEvent.Compile(3, 3, 2))
        assertEquals(listOf("n2", "n3"), result.selection.byTime.map { it.id })
    }

    @Test
    fun `different days form separate groups`() {
        val day = NoteflorilegiumHost.DAY_MS
        val host = seededHost(
            listOf(entry("n1", "b1", "c1", 0L, 5), entry("n2", "b1", "c1", day, 5), entry("n3", "b1", "c1", day * 2L, 5)),
        )
        val result = host.accept(FlorilegiumEvent.Compile(3, 3, 1))
        assertEquals(3, result.selection.byTime.size)
        assertEquals(setOf("0", "1", "2"), result.selection.byTime.map { it.groupKey }.toSet())
    }

    @Test
    fun `cap below one is invalid failed`() {
        val host = seededHost(listOf(entry("n1", "b1", "c1", 0L, 5)))
        val result = host.accept(FlorilegiumEvent.Compile(0, 2, 2))
        assertEquals(FlorilegiumMark.Invalid, result.mark)
        assertEquals(FlorilegiumStage.Failed, host.stage())
        assertTrue(result.selection.byBook.isEmpty())
    }

    @Test
    fun `compile on empty source returns empty source`() {
        val host = seededHost(emptyList())
        val result = host.accept(FlorilegiumEvent.Compile(2, 2, 2))
        assertEquals(FlorilegiumMark.EmptySource, result.mark)
        assertEquals(FlorilegiumStage.Empty, host.stage())
    }

    @Test
    fun `selection snapshot is immutable`() {
        val host = seededHost(listOf(entry("n1", "b1", "c1", 0L, 5)))
        host.accept(FlorilegiumEvent.Compile(2, 2, 2))
        val snap = host.selection()
        host.accept(FlorilegiumEvent.DataReady(listOf(entry("n2", "b2", "c2", 0L, 4))))
        assertEquals(1, snap.byBook.size)
        assertTrue(host.selection().byBook.isEmpty())
    }

    @Test
    fun `reset clears selection`() {
        val host = seededHost(listOf(entry("n1", "b1", "c1", 0L, 5)))
        host.accept(FlorilegiumEvent.Compile(2, 2, 2))
        host.accept(FlorilegiumEvent.Reset)
        assertTrue(host.selection().byBook.isEmpty())
        assertEquals(FlorilegiumStage.Empty, host.stage())
    }

    @Test
    fun `stats bucket counts`() {
        val host = seededHost(
            listOf(entry("n1", "b1", "c1", 0L, 5), entry("n2", "b1", "c1", 0L, 7), entry("n3", "b2", "c2", 0L, 6)),
        )
        host.accept(FlorilegiumEvent.Compile(1, 1, 1))
        val s = host.stats().snapshot()
        assertEquals(1, s["compiled"])
        assertEquals(3, s["entries"])
        // dropped 仅按 bookId 截断口径计（NoteflorilegiumHost.kt L66）：byBook 分组 b1 取 1、b2 取 1，留 2，3−2=1。
        assertEquals(1, s["dropped"])
        assertEquals(0, s["invalid"])
    }

    @Test
    fun `invalid entries are skipped and degrade`() {
        val host = seededHost(listOf(entry("n1", "b1", "c1", 0L, 5), entry("n2", "", "c2", 0L, 4)))
        val result = host.accept(FlorilegiumEvent.Compile(2, 2, 2))
        assertEquals(1, result.selection.byBook.size)
        assertEquals(FlorilegiumStage.Degraded, host.stage())
        assertEquals(1, host.stats().snapshot()["invalid"])
    }

    @Test
    fun `negative cap invalid and empty baseline zero`() {
        val host = seededHost(listOf(entry("n1", "b1", "c1", 0L, 5)))
        val result = host.accept(FlorilegiumEvent.Compile(-1, 2, 2))
        assertEquals(FlorilegiumMark.Invalid, result.mark)
        val base = NoteflorilegiumStats.Empty.snapshot()
        assertEquals(4, base.size)
        assertTrue(base.values.all { it == 0 })
    }

    @Test
    fun `reset keeps compiled ledger and rank from zero`() {
        val host = seededHost(listOf(entry("n1", "b1", "c1", 0L, 5), entry("n2", "b1", "c1", 0L, 7)))
        host.accept(FlorilegiumEvent.Compile(1, 1, 1))
        val rank = host.selection().byBook.first().rank
        host.accept(FlorilegiumEvent.Reset)
        assertEquals(0, rank)
        assertEquals(1, host.stats().snapshot()["compiled"])
        assertEquals(2, host.stats().snapshot()["entries"])
    }
}
