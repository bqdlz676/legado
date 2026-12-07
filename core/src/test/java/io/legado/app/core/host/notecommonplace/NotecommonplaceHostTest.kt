package io.legado.app.core.host.notecommonplace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** notecommonplace 去重合并纯 JVM 单测；断言均为具体值。 */
class NotecommonplaceHostTest {

    private fun entry(
        id: String,
        book: String,
        chapter: String,
        start: Int,
        end: Int,
        text: String,
        atMs: Long,
    ) = CommonplaceEntry(id, book, chapter, start, end, text, atMs)

    @Test
    fun `first entry is recorded once`() {
        val host = NotecommonplaceHost()
        val result = host.accept(
            CommonplaceEvent.Ingest(entry("a1", "book", "ch1", 0, 12, "山水", 100L)),
        )
        assertEquals(CommonplaceMark.Ok, result.mark)
        assertEquals(1, result.notes.size)
        assertEquals(1, result.notes.first().occurrences)
        assertEquals(CommonplaceStage.Ready, host.stage())
    }

    @Test
    fun `duplicate same book chapter range merges keeping earliest`() {
        val host = NotecommonplaceHost()
        host.accept(CommonplaceEvent.Ingest(entry("a1", "book", "ch1", 0, 12, "山水", 500L)))
        val result = host.accept(
            CommonplaceEvent.Ingest(entry("a2", "book", "ch1", 0, 12, "山水重录", 600L)),
        )
        assertEquals(CommonplaceMark.Merged, result.mark)
        val note = result.notes.first()
        assertEquals(2, note.occurrences)
        assertEquals("a1", note.representative.id)
        assertEquals(500L, note.representative.createdAtMs)
        assertEquals(CommonplaceStage.Degraded, host.stage())
    }

    @Test
    fun `three identical entries accumulate to three`() {
        val host = NotecommonplaceHost()
        host.accept(CommonplaceEvent.Ingest(entry("a1", "b", "c", 1, 9, "x", 100L)))
        host.accept(CommonplaceEvent.Ingest(entry("a2", "b", "c", 1, 9, "x", 200L)))
        val result = host.accept(CommonplaceEvent.Ingest(entry("a3", "b", "c", 1, 9, "x", 300L)))
        assertEquals(3, result.notes.first().occurrences)
        assertEquals(listOf("a2", "a3"), result.notes.first().duplicateIds)
    }

    @Test
    fun `different book does not merge`() {
        val host = NotecommonplaceHost()
        host.accept(CommonplaceEvent.Ingest(entry("a1", "bookA", "c", 0, 12, "x", 100L)))
        val result = host.accept(CommonplaceEvent.Ingest(entry("a2", "bookB", "c", 0, 12, "x", 200L)))
        assertEquals(2, result.notes.size)
    }

    @Test
    fun `blank book id is invalid`() {
        val host = NotecommonplaceHost()
        val result = host.accept(CommonplaceEvent.Ingest(entry("a1", "  ", "c", 0, 12, "x", 100L)))
        assertEquals(CommonplaceMark.Invalid, result.mark)
        assertEquals(CommonplaceStage.Failed, host.stage())
        assertTrue(result.notes.isEmpty())
    }

    @Test
    fun `negative offset is invalid`() {
        val host = NotecommonplaceHost()
        val result = host.accept(CommonplaceEvent.Ingest(entry("a1", "b", "c", -1, 3, "x", 100L)))
        assertEquals(CommonplaceMark.Invalid, result.mark)
        assertTrue(result.notes.isEmpty())
    }

    @Test
    fun `duplicate ids keep arrival order`() {
        val host = NotecommonplaceHost()
        host.accept(CommonplaceEvent.Ingest(entry("a1", "b", "c", 0, 12, "x", 100L)))
        host.accept(CommonplaceEvent.Ingest(entry("a2", "b", "c", 0, 12, "x", 200L)))
        assertEquals(listOf("a2"), host.notes().first().duplicateIds)
    }

    @Test
    fun `earlier arrival replaces representative`() {
        val host = NotecommonplaceHost()
        host.accept(CommonplaceEvent.Ingest(entry("a1", "b", "c", 0, 12, "晚到", 500L)))
        host.accept(CommonplaceEvent.Ingest(entry("a2", "b", "c", 0, 12, "早到", 100L)))
        val note = host.notes().first()
        assertEquals("a2", note.representative.id)
        assertEquals(100L, note.representative.createdAtMs)
        assertEquals(listOf("a1"), note.duplicateIds)
        assertEquals(2, note.occurrences)
    }

    @Test
    fun `empty source lands empty`() {
        val host = NotecommonplaceHost()
        host.accept(CommonplaceEvent.DataReady(emptyList()))
        assertEquals(CommonplaceStage.Empty, host.stage())
        assertTrue(host.notes().isEmpty())
    }

    @Test
    fun `reset clears table`() {
        val host = NotecommonplaceHost()
        host.accept(CommonplaceEvent.Ingest(entry("a1", "b", "c", 0, 12, "x", 100L)))
        host.accept(CommonplaceEvent.Reset)
        assertTrue(host.notes().isEmpty())
        assertEquals(CommonplaceStage.Empty, host.stage())
    }

    @Test
    fun `stats bucket counts`() {
        val host = NotecommonplaceHost()
        host.accept(CommonplaceEvent.Ingest(entry("a1", "b", "c", 0, 12, "x", 100L)))
        host.accept(CommonplaceEvent.Ingest(entry("a2", "b", "c", 0, 12, "x", 200L)))
        host.accept(CommonplaceEvent.Ingest(entry("a3", "b", "c", 5, 9, "y", 300L)))
        host.accept(CommonplaceEvent.Ingest(entry("a4", "", "c", 0, 12, "z", 400L)))
        val s = host.stats().snapshot()
        assertEquals(3, s["ingested"])
        assertEquals(1, s["merged"])
        assertEquals(1, s["invalid"])
        assertEquals(2, s["survivors"])
    }

}
