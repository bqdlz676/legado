package io.legado.app.ui2.shelfpage

import io.legado.app.ui2.shelfpage.state.ShelfBook
import io.legado.app.ui2.shelfpage.state.ShelfGroup
import io.legado.app.ui2.shelfpage.state.SortKey
import io.legado.app.ui2.shelfpage.state.groupByReading
import io.legado.app.ui2.shelfpage.state.sortForShelf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分组四归类 / 空组剔除 / 三口径排序稳定性纯函数单测。
 */
class ShelfGroupingTest {

    private fun book(id: String, progress: Float, unread: Int) =
        ShelfBook.of(id = id, title = id, author = "", coverSeed = 0L, progress = progress, unread = unread, spineWidthDp = 28f)

    @Test
    fun `reading book with unread goes to reading group`() {
        val result = groupByReading(listOf(book("a", 0.5f, 3)))
        assertEquals(listOf("a"), result[ShelfGroup.READING]?.map { it.id })
    }

    @Test
    fun `zero progress book goes to unread group`() {
        val result = groupByReading(listOf(book("a", 0f, 5)))
        assertEquals(listOf("a"), result[ShelfGroup.UNREAD]?.map { it.id })
    }

    @Test
    fun `full progress book goes to finished group`() {
        val result = groupByReading(listOf(book("a", 1f, 0)))
        assertEquals(listOf("a"), result[ShelfGroup.FINISHED]?.map { it.id })
    }

    @Test
    fun `half progress with zero unread goes to stalled group`() {
        val result = groupByReading(listOf(book("a", 0.3f, 0)))
        assertEquals(listOf("a"), result[ShelfGroup.STALLED]?.map { it.id })
    }

    @Test
    fun `empty groups are omitted from result`() {
        val result = groupByReading(listOf(book("a", 1f, 0), book("b", 1f, 0)))
        assertEquals(setOf(ShelfGroup.FINISHED), result.keys)
    }

    @Test
    fun `empty list yields empty map without crash`() {
        assertTrue(groupByReading(emptyList()).isEmpty())
    }

    @Test
    fun `group order follows fixed shelf order`() {
        val books = listOf(
            book("a", 0.5f, 2),
            book("b", 0f, 1),
            book("c", 1f, 0),
            book("d", 0.2f, 0),
        )
        assertEquals(ShelfGroup.order, groupByReading(books).keys.toList())
    }

    @Test
    fun `recent sort keeps input order`() {
        val books = listOf(book("a", 0.1f, 0), book("b", 0.9f, 2), book("c", 0.4f, 1))
        val sorted = sortForShelf(books, SortKey.Recent)
        assertEquals(listOf("a", "b", "c"), sorted.map { it.id })
    }

    @Test
    fun `title sort orders by title case-insensitively`() {
        val books = listOf(book("b", 0f, 0), book("a", 0f, 0), book("c", 0f, 0))
        val sorted = sortForShelf(books, SortKey.Title)
        assertEquals(listOf("a", "b", "c"), sorted.map { it.id })
    }

    @Test
    fun `progress sort orders descending`() {
        val books = listOf(book("a", 0.2f, 0), book("b", 0.9f, 0), book("c", 0.5f, 0))
        val sorted = sortForShelf(books, SortKey.Progress)
        assertEquals(listOf("b", "c", "a"), sorted.map { it.id })
    }

    @Test
    fun `title sort is stable for equal titles`() {
        val books = listOf(book("a", 0f, 0), book("b", 0f, 0), book("c", 0f, 0)).map {
            it.copy(title = "同题")
        }
        val sorted = sortForShelf(books, SortKey.Title)
        assertEquals(listOf("a", "b", "c"), sorted.map { it.id })
    }

    @Test
    fun `progress sort is stable for equal progress`() {
        val books = listOf(book("a", 0.5f, 0), book("b", 0.5f, 0), book("c", 0.5f, 0))
        val sorted = sortForShelf(books, SortKey.Progress)
        assertEquals(listOf("a", "b", "c"), sorted.map { it.id })
    }

    @Test
    fun `recent sort returns a new list leaving original untouched`() {
        val books = listOf(book("a", 0.1f, 0), book("b", 0.2f, 0))
        val sorted = sortForShelf(books, SortKey.Recent)
        assertTrue(sorted !== books)
        assertEquals(books.map { it.id }, sorted.map { it.id })
    }

    @Test
    fun `non finite progress book falls into unread group`() {
        val result = groupByReading(listOf(book("a", Float.NaN, 0)))
        assertEquals(listOf("a"), result[ShelfGroup.UNREAD]?.map { it.id })
    }
}
