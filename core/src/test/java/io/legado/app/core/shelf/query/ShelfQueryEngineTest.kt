package io.legado.app.core.shelf.query

import io.legado.app.core.shelf.model.ShelfBook
import io.legado.app.core.shelf.model.ShelfGroup
import io.legado.app.core.shelf.model.ShelfQuery
import io.legado.app.core.shelf.model.ShelfSort
import io.legado.app.core.shelf.store.InMemoryShelfStore
import io.legado.app.core.shelf.store.ShelfIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 查询引擎与门面单测：锁定过滤 + 排序 + 分页三段流水线、offset 越界空页、limit ≤ 0 回落 50、
 * 同值按 id 升序的稳定序、statsOf 分桶合计等于总数与体积求和、Service 归一写盘与移除。纯 JVM，org.junit。
 */
class ShelfQueryEngineTest {

    private fun book(
        id: String,
        title: String = "书名",
        author: String = "作者",
        group: ShelfGroup = ShelfGroup.Reading,
        progress: Float = 0.5f,
        unread: Int = 1,
        lastReadAt: Long = 1000L,
        sizeBytes: Long = 100L,
        sourceId: String = "src",
    ) = ShelfBook(id, title, author, group, progress, unread, lastReadAt, sizeBytes, sourceId)

    private fun engine(books: List<ShelfBook>) = ShelfQueryEngine(ShelfIndex(books))

    /** 标准三册：a 最近 / 最大，c 居中，b 最早 / 最小。 */
    private fun standardBooks(): List<ShelfBook> = listOf(
        book("a", title = "阿", lastReadAt = 3000L, sizeBytes = 300L, progress = 0.3f),
        book("b", title = "并", lastReadAt = 1000L, sizeBytes = 100L, progress = 0.7f),
        book("c", title = "策", lastReadAt = 2000L, sizeBytes = 200L, progress = 0.5f),
    )

    @Test
    fun filterByGroup() {
        val books = listOf(
            book("a", group = ShelfGroup.Reading),
            book("b", group = ShelfGroup.Finished),
        )
        val page = engine(books).run(ShelfQuery(group = ShelfGroup.Reading))
        assertEquals(1, page.total)
        assertEquals("a", page.items.first().id)
    }

    @Test
    fun filterByKeyword() {
        val books = listOf(book("a", title = "红楼"), book("b", title = "西游"))
        val page = engine(books).run(ShelfQuery(keyword = "红"))
        assertEquals(1, page.total)
        assertEquals("a", page.items.first().id)
    }

    @Test
    fun filterGroupAndKeywordCombined() {
        val books = listOf(
            book("a", title = "红楼", group = ShelfGroup.Reading),
            book("b", title = "红楼", group = ShelfGroup.Finished),
            book("c", title = "西游", group = ShelfGroup.Reading),
        )
        val page = engine(books).run(ShelfQuery(keyword = "红", group = ShelfGroup.Reading))
        assertEquals(1, page.total)
        assertEquals("a", page.items.first().id)
    }

    @Test
    fun sortRecentDescending() {
        val page = engine(standardBooks()).run(ShelfQuery(sort = ShelfSort.Recent))
        assertEquals(listOf("a", "c", "b"), page.items.map { it.id })
    }

    @Test
    fun sortTitleAscending() {
        val page = engine(standardBooks()).run(ShelfQuery(sort = ShelfSort.Title))
        assertEquals(listOf("b", "c", "a"), page.items.map { it.id })
    }

    @Test
    fun sortProgressDescending() {
        val page = engine(standardBooks()).run(ShelfQuery(sort = ShelfSort.Progress))
        assertEquals(listOf("b", "c", "a"), page.items.map { it.id })
    }

    @Test
    fun sortSizeDescending() {
        val page = engine(standardBooks()).run(ShelfQuery(sort = ShelfSort.Size))
        assertEquals(listOf("a", "c", "b"), page.items.map { it.id })
    }

    @Test
    fun paginationFirstPageHasMore() {
        val page = engine(standardBooks()).run(ShelfQuery(limit = 2))
        assertEquals(3, page.total)
        assertEquals(2, page.items.size)
        assertTrue(page.hasMore)
    }

    @Test
    fun paginationSecondPage() {
        val page = engine(standardBooks()).run(ShelfQuery(offset = 2, limit = 2))
        assertEquals(1, page.items.size)
        assertEquals("b", page.items.first().id)
        assertTrue(!page.hasMore)
    }

    @Test
    fun offsetBeyondRangeReturnsEmptyPageHasMoreFalse() {
        val page = engine(standardBooks()).run(ShelfQuery(offset = 10))
        assertTrue(page.items.isEmpty())
        assertEquals(3, page.total)
        assertTrue(!page.hasMore)
    }

    @Test
    fun limitZeroFallsBackToFifty() {
        val page = engine(standardBooks()).run(ShelfQuery(limit = 0))
        assertEquals(3, page.items.size)
        assertTrue(!page.hasMore)
    }

    @Test
    fun limitNegativeFallsBackToFifty() {
        val page = engine(standardBooks()).run(ShelfQuery(limit = -3))
        assertEquals(3, page.items.size)
    }

    @Test
    fun tieSameRecentBrokenByIdAscending() {
        val books = listOf(
            book("b", lastReadAt = 5000L),
            book("a", lastReadAt = 5000L),
        )
        val page = engine(books).run(ShelfQuery(sort = ShelfSort.Recent))
        assertEquals(listOf("a", "b"), page.items.map { it.id })
    }

    @Test
    fun statsOfBucketsSumToTotal() {
        val books = listOf(
            book("a", group = ShelfGroup.Reading),
            book("b", group = ShelfGroup.Reading),
            book("c", group = ShelfGroup.Unread),
            book("d", group = ShelfGroup.Finished),
            book("e", group = ShelfGroup.Stalled),
        )
        val stats = statsOf(books)
        assertEquals(5, stats.total)
        assertEquals(2, stats.reading)
        assertEquals(1, stats.unread)
        assertEquals(1, stats.finished)
        assertEquals(1, stats.stalled)
        assertEquals(5, stats.reading + stats.unread + stats.finished + stats.stalled)
    }

    @Test
    fun statsOfTotalBytesSums() {
        val books = listOf(
            book("a", sizeBytes = 100L),
            book("b", sizeBytes = 250L),
        )
        assertEquals(350L, statsOf(books).totalBytes)
    }

    @Test
    fun serviceUpsertNormalizesAndPersists() {
        val service = ShelfService(InMemoryShelfStore())
        service.upsert(
            book("x", progress = 2f, unread = -2, title = "   "),
        )
        val refreshed = service.refresh()
        assertEquals(1, refreshed.size)
        val stored = refreshed.first()
        assertEquals(1f, stored.progress, 1e-9f)
        assertEquals(0, stored.unread)
        assertEquals("未命名", stored.title)
    }

    @Test
    fun serviceRemoveById() {
        val service = ShelfService(InMemoryShelfStore())
        service.upsert(book("a"))
        service.upsert(book("b"))
        service.remove("a")
        val refreshed = service.refresh()
        assertEquals(1, refreshed.size)
        assertEquals("b", refreshed.first().id)
    }

    @Test
    fun serviceQueryGoesThroughEngine() {
        val service = ShelfService(
            InMemoryShelfStore(
                listOf(
                    book("a", group = ShelfGroup.Reading),
                    book("b", group = ShelfGroup.Unread),
                ),
            ),
        )
        val page = service.query(ShelfQuery(group = ShelfGroup.Unread))
        assertEquals(1, page.total)
        assertEquals("b", page.items.first().id)
    }
}
