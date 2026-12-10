package io.legado.app.core.host.markbatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签批量操作单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 框架仅用 org.junit 4，未引入内置测试断言库。
 */
class MarkBatchTest {

    private fun host() = MarkBatchHost()

    private fun item(
        bookId: String = "b1",
        chapter: Int = 0,
        start: Int = 10,
        end: Int = 20,
        note: String = "",
    ) = BatchItem(bookId = bookId, chapterIndex = chapter, start = start, end = end, note = note)

    private fun seed(): List<BatchItem> = listOf(
        item(chapter = 0, start = 10, end = 20, note = "注一"),
        item(chapter = 0, start = 30, end = 40, note = "注二"),
        item(chapter = 1, start = 5, end = 15, note = "注三"),
    )

    @Test
    fun `load dedups by key and keeps first in original order`() {
        val h = host()
        val dup = item(chapter = 0, start = 10, end = 20, note = "覆盖注")
        h.load(listOf(dup, seed()[0], seed()[1], seed()[2]))
        assertEquals(3, h.size())
        // 去重保留先到者（MarkBatchHost.kt L37-39）：dup 在装载序首位，同键先到，批注保留「覆盖注」。
        assertEquals("覆盖注", h.all()[0].note)
        assertEquals(10, h.all()[0].start)
        assertEquals(30, h.all()[1].start)
        assertEquals(5, h.all()[2].start)
    }

    @Test
    fun `toggle double click returns to false`() {
        val h = host()
        h.load(seed())
        val key = keyOf(h.all()[0])
        assertTrue(h.toggle(key))
        assertFalse(h.toggle(key))
        assertTrue(h.selected().isEmpty())
    }

    @Test
    fun `selectAll selects every loaded item`() {
        val h = host()
        h.load(seed())
        assertEquals(3, h.selectAll())
        assertEquals(3, h.selected().size)
    }

    @Test
    fun `clear empties selection but keeps items`() {
        val h = host()
        h.load(seed())
        h.selectAll()
        h.clear()
        assertTrue(h.selected().isEmpty())
        assertEquals(3, h.size())
    }

    @Test
    fun `applyDelete with empty selection returns empty list without throwing`() {
        val h = host()
        h.load(seed())
        assertEquals(emptyList<BatchItem>(), h.applyDelete())
        assertEquals(3, h.size())
    }

    @Test
    fun `after delete selection is cleared and survivors stay in order`() {
        val h = host()
        h.load(seed())
        h.toggle(keyOf(h.all()[0]))
        h.toggle(keyOf(h.all()[2]))
        val removed = h.applyDelete()
        assertEquals(2, removed.size)
        assertTrue(h.selected().isEmpty())
        assertEquals(1, h.size())
        assertEquals(30, h.all()[0].start)
    }

    @Test
    fun `retag blank tag returns zero and leaves notes unchanged`() {
        val h = host()
        h.load(seed())
        h.selectAll()
        assertEquals(0, h.applyRetag("   "))
        assertEquals("注一", h.all()[0].note)
        assertEquals("注三", h.all()[2].note)
    }

    @Test
    fun `retag counts affected items and writes tag onto selection`() {
        val h = host()
        h.load(seed())
        h.toggle(keyOf(h.all()[0]))
        h.toggle(keyOf(h.all()[1]))
        assertEquals(2, h.applyRetag("新标"))
        assertEquals("新标", h.all()[0].note)
        assertEquals("新标", h.all()[1].note)
        assertEquals("注三", h.all()[2].note)
    }

    @Test
    fun `exportLines writes placeholder for empty note`() {
        val h = host()
        h.load(listOf(item(chapter = 2, start = 0, end = 9, note = "")))
        val line = h.exportLines().single()
        assertEquals("2||0-9||$NOTE_PLACEHOLDER", line)
    }

    @Test
    fun `exportLines keeps chapter range and note format`() {
        val h = host()
        h.load(listOf(item(chapter = 4, start = 120, end = 135, note = "段落")))
        assertEquals("4||120-135||段落", h.exportLines().single())
    }

    @Test
    fun `stats four counters bump independently`() {
        var s = MarkBatchStats.Empty
        s = s.bumpLoaded(3).bumpSelected(2).bumpDeleted(1).bumpRetagged(2)
        val snap = s.snapshot()
        assertEquals(3, snap.loaded)
        assertEquals(2, snap.selected)
        assertEquals(1, snap.deleted)
        assertEquals(2, snap.retagged)
    }

    @Test
    fun `stats merge sums fields and satisfies associativity`() {
        val a = MarkBatchStats(loaded = 1, selected = 2, deleted = 3, retagged = 4)
        val b = MarkBatchStats(loaded = 5, selected = 6, deleted = 7, retagged = 8)
        val c = MarkBatchStats(loaded = 9, selected = 10, deleted = 11, retagged = 12)
        val left = a.merge(b).merge(c)
        val right = a.merge(b.merge(c))
        assertEquals(left, right)
        assertEquals(15, left.snapshot().loaded)
        assertEquals(18, left.snapshot().selected)
        assertEquals(21, left.snapshot().deleted)
        assertEquals(24, left.snapshot().retagged)
    }

    @Test
    fun `snapshot is immutable after later bumps`() {
        var s = MarkBatchStats.Empty.bumpLoaded(2)
        val snap = s.snapshot()
        s = s.bumpDeleted(4)
        assertEquals(2, snap.loaded)
        assertEquals(0, snap.deleted)
        assertEquals(4, s.snapshot().deleted)
    }

    @Test
    fun `toggle unknown key returns false without changing selection`() {
        val h = host()
        h.load(seed())
        assertFalse(h.toggle("nope#0#0#0"))
        assertEquals(0, h.selected().size)
    }

    @Test
    fun `selected preserves original load order`() {
        val h = host()
        h.load(seed())
        h.toggle(keyOf(h.all()[2]))
        h.toggle(keyOf(h.all()[0]))
        val picked = h.selected()
        assertEquals(2, picked.size)
        assertEquals(10, picked[0].start)
        assertEquals(5, picked[1].start)
    }

    @Test
    fun `host accumulates loaded selected deleted retagged stats`() {
        val h = host()
        h.load(seed())
        h.toggle(keyOf(h.all()[0]))
        h.selectAll()
        h.applyDelete()
        h.load(seed())
        h.selectAll()
        h.applyRetag("标")
        val snap = h.stats.snapshot()
        assertEquals(6, snap.loaded)
        assertEquals(6, snap.selected)
        assertEquals(3, snap.deleted)
        assertEquals(3, snap.retagged)
    }

    @Test
    fun `second load clears previous selection`() {
        val h = host()
        h.load(seed())
        h.toggle(keyOf(h.all()[0]))
        h.load(seed())
        assertTrue(h.selected().isEmpty())
    }

    @Test
    fun `empty load yields empty export`() {
        val h = host()
        h.load(emptyList())
        assertEquals(0, h.size())
        assertTrue(h.exportLines().isEmpty())
    }

    @Test
    fun `repeated select all adds nothing`() {
        val h = host()
        h.load(seed())
        assertEquals(3, h.selectAll())
        assertEquals(0, h.selectAll())
    }

    @Test
    fun `empty stats is merge identity`() {
        val b = MarkBatchStats(1, 2, 3, 4)
        assertEquals(b, MarkBatchStats.Empty.merge(b))
    }
}
