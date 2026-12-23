package io.legado.app.core.shelf.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架模型纯函数单测：锁定 normalized 边界（进度夹取、未读归 0、空白标题兜底）、
 * groupOf 四态优先序与闲置阈值、查询默认值与分页页面对象。纯 JVM，org.junit，禁 kotlin.test。
 */
class ShelfModelTest {

    private companion object {
        const val DELTA: Float = 1e-9f
    }

    private fun book(
        id: String = "b1",
        title: String = "书名",
        author: String = "作者",
        group: ShelfGroup = ShelfGroup.Reading,
        progress: Float = 0.5f,
        unread: Int = 3,
        lastReadAt: Long = 1000L,
        sizeBytes: Long = 2048L,
        sourceId: String = "src",
    ) = ShelfBook(id, title, author, group, progress, unread, lastReadAt, sizeBytes, sourceId)

    @Test
    fun progressAboveOneClampsToOne() {
        val normalized = book(progress = 1.5f).normalized()
        assertEquals(1f, normalized.progress, DELTA)
    }

    @Test
    fun progressBelowZeroClampsToZero() {
        val normalized = book(progress = -0.4f).normalized()
        assertEquals(0f, normalized.progress, DELTA)
    }

    @Test
    fun progressInsideRangeKept() {
        val normalized = book(progress = 0.37f).normalized()
        assertEquals(0.37f, normalized.progress, DELTA)
    }

    @Test
    fun nanProgressNormalizesToZero() {
        val normalized = book(progress = Float.NaN).normalized()
        assertEquals(0f, normalized.progress, DELTA)
    }

    @Test
    fun unreadNegativeBecomesZero() {
        val normalized = book(unread = -7).normalized()
        assertEquals(0, normalized.unread)
    }

    @Test
    fun unreadZeroKept() {
        val normalized = book(unread = 0).normalized()
        assertEquals(0, normalized.unread)
    }

    @Test
    fun unreadPositiveKept() {
        val normalized = book(unread = 5).normalized()
        assertEquals(5, normalized.unread)
    }

    @Test
    fun blankTitleFallbackNamed() {
        val normalized = book(title = "").normalized()
        assertEquals("未命名", normalized.title)
    }

    @Test
    fun whitespaceOnlyTitleFallbackNamed() {
        val normalized = book(title = "   \t ").normalized()
        assertEquals("未命名", normalized.title)
    }

    @Test
    fun normalTitleKept() {
        val normalized = book(title = "  红楼梦 ").normalized()
        assertEquals("  红楼梦 ", normalized.title)
    }

    @Test
    fun groupOfFinishedWhenProgressReachesOne() {
        assertEquals(ShelfGroup.Finished, groupOf(1f, 0, 0))
    }

    @Test
    fun groupOfReadingWhenInProgressWithUnread() {
        assertEquals(ShelfGroup.Reading, groupOf(0.5f, 2, 5))
    }

    @Test
    fun groupOfUnreadWhenFresh() {
        assertEquals(ShelfGroup.Unread, groupOf(0f, 0, 2))
    }

    @Test
    fun groupOfStalledWhenIdleThirtyAndNotFinished() {
        assertEquals(ShelfGroup.Stalled, groupOf(0.5f, 0, 30))
    }

    @Test
    fun groupOfReadingBeatsStalledWhenUnreadPositive() {
        assertEquals(ShelfGroup.Reading, groupOf(0.5f, 1, 40))
    }

    @Test
    fun groupOfIdleTwentyNineNotStalled() {
        assertEquals(ShelfGroup.Unread, groupOf(0.5f, 0, 29))
    }

    @Test
    fun groupOfFinishedBeatsReadingAndStalled() {
        assertEquals(ShelfGroup.Finished, groupOf(1f, 9, 40))
    }

    @Test
    fun queryDefaultsAndPageFieldsKept() {
        val query = ShelfQuery()
        assertTrue(query.keyword.isEmpty())
        assertEquals(null, query.group)
        assertEquals(ShelfSort.Recent, query.sort)
        assertEquals(0, query.offset)
        assertEquals(50, query.limit)

        val page = ShelfPage(items = listOf(book()), total = 1, hasMore = false)
        assertEquals(1, page.total)
        assertEquals(1, page.items.size)
        assertTrue(!page.hasMore)
    }
}
