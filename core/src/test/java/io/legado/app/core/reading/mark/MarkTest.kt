package io.legado.app.core.reading.mark

import io.legado.app.core.reading.model.ReadingBookmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标注层纯 JVM 单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：内存书签库去重覆盖 / 删除 / 排序、高亮相交判定、区间合并规则（区间并集、
 * 颜色取前者、批注去重拼接）、区间查询的章过滤与起点升序。
 */
class MarkTest {

    private fun bookmark(id: String, chapter: Int, offset: Int, note: String = "") =
        ReadingBookmark(id = id, chapterIndex = chapter, charOffset = offset, note = note, createdAt = 1_000L)

    private fun highlight(
        id: String,
        chapter: Int,
        start: Int,
        end: Int,
        color: String = "gold",
        note: String = "",
    ) = Highlight(id, chapter, start, end, color, note)

    @Test
    fun `书签写入后可按书读回`() {
        val store = InMemoryBookmarkStore()
        store.add("book-1", bookmark("a", 0, 5))
        assertEquals(1, store.list("book-1").size)
        assertTrue(store.list("book-other").isEmpty())
    }

    @Test
    fun `同章同偏移书签去重后写覆盖`() {
        val store = InMemoryBookmarkStore()
        store.add("book-1", bookmark("old", 0, 5, "旧注"))
        store.add("book-1", bookmark("new", 0, 5, "新注"))
        val list = store.list("book-1")
        assertEquals(1, list.size)
        assertEquals("new", list.first().id)
        assertEquals("新注", list.first().note)
    }

    @Test
    fun `按书签 id 删除对应条目`() {
        val store = InMemoryBookmarkStore()
        store.add("book-1", bookmark("a", 0, 1))
        store.add("book-1", bookmark("b", 1, 2))
        store.remove("book-1", "a")
        assertEquals(1, store.list("book-1").size)
        assertEquals("b", store.list("book-1").first().id)
    }

    @Test
    fun `书签列表按章号偏移升序`() {
        val store = InMemoryBookmarkStore()
        store.add("book-1", bookmark("c", 1, 20))
        store.add("book-1", bookmark("a", 0, 5))
        store.add("book-1", bookmark("b", 0, 2))
        val list = store.list("book-1")
        assertEquals(listOf("b", "a", "c"), list.map { it.id })
    }

    @Test
    fun `高亮区间相交判定命中`() {
        val a = highlight("a", 0, 0, 4)
        val b = highlight("b", 0, 3, 6)
        assertTrue(a.overlaps(b))
    }

    @Test
    fun `高亮相邻区间不算相交`() {
        val a = highlight("a", 0, 0, 2)
        val b = highlight("b", 0, 2, 4)
        assertFalse(a.overlaps(b))
    }

    @Test
    fun `跨章高亮不相交`() {
        val a = highlight("a", 0, 0, 4)
        val b = highlight("b", 1, 1, 5)
        assertFalse(a.overlaps(b))
    }

    @Test
    fun `合并相交高亮取区间并集`() {
        val a = listOf(highlight("a", 0, 0, 4, "red", "注一"))
        val merged = Highlight.merge(a, highlight("b", 0, 2, 6, "blue", "注二"))
        assertEquals(1, merged.size)
        assertEquals(0, merged.first().startOffset)
        assertEquals(6, merged.first().endOffset)
    }

    @Test
    fun `合并颜色取前者既有高亮色槽`() {
        val a = listOf(highlight("a", 0, 0, 4, "red", "注一"))
        val merged = Highlight.merge(a, highlight("b", 0, 2, 6, "blue", "注二"))
        assertEquals("red", merged.first().colorSlot)
    }

    @Test
    fun `合并批注相同去重不同拼接`() {
        val same = Highlight.merge(
            listOf(highlight("a", 0, 0, 4, "red", "同注")),
            highlight("b", 0, 2, 6, "blue", "同注"),
        )
        assertEquals("同注", same.first().note)

        val joined = Highlight.merge(
            listOf(highlight("a", 0, 0, 4, "red", "注一")),
            highlight("b", 0, 2, 6, "blue", "注二"),
        )
        assertEquals("注一｜注二", joined.first().note)
    }

    @Test
    fun `不相交高亮原样保留并追加新条目`() {
        val a = listOf(highlight("a", 0, 0, 2))
        val merged = Highlight.merge(a, highlight("b", 0, 5, 8))
        assertEquals(2, merged.size)
        assertEquals("a", merged.first().id)
        assertEquals("b", merged.last().id)
    }

    @Test
    fun `区间查询按章过滤`() {
        val highlights = listOf(highlight("a", 0, 0, 4), highlight("b", 1, 1, 5))
        val result = highlightsIn(highlights, chapterIndex = 0, range = 0..10)
        assertEquals(1, result.size)
        assertEquals("a", result.first().id)
    }

    @Test
    fun `区间查询半开相交相邻不命中`() {
        val highlights = listOf(highlight("a", 0, 0, 4))
        assertTrue(highlightsIn(highlights, 0, range = 4..8).isEmpty())
        assertEquals(1, highlightsIn(highlights, 0, range = 3..5).size)
    }

    @Test
    fun `区间查询结果按起点升序`() {
        val highlights = listOf(
            highlight("c", 0, 8, 10),
            highlight("a", 0, 0, 2),
            highlight("b", 0, 4, 6),
        )
        val result = highlightsIn(highlights, 0, range = 0..10)
        assertEquals(listOf("a", "b", "c"), result.map { it.id })
    }
}
