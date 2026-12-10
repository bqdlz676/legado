package io.legado.app.ui.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShelfSortPlanner] 纯 JVM 单测：四键切换、稳定保序、缺值落尾、六类边界与留痕计数。
 *
 * 只用 org.junit，不触 Android / Compose 运行时；断言落到 id 序列、结论类型与留痕字段，
 * 均可失败，禁空断言。
 */
class ShelfSortPlannerTest {

    /** 构造一本测试书：时间默认 100L，标题 / 作者按 id 派生。 */
    private fun book(
        id: String,
        title: String = "书$id",
        author: String = "作者$id",
        lastReadTime: Long? = 100L,
        addedTime: Long? = 100L,
    ) = ShelfSortBook(
        id = id,
        title = title,
        author = author,
        lastReadTime = lastReadTime,
        addedTime = addedTime,
    )

    /** 取成功态 id 序列；非成功态直接抛 ClassCastException，假绿即被打断。 */
    private fun idsOf(outcome: ShelfSortOutcome): List<String> =
        (outcome as ShelfSortOutcome.Sorted).books.map { it.id }

    @Test
    fun `last read key puts newer read time first`() {
        val older = book("a", lastReadTime = 100L)
        val newer = book("b", lastReadTime = 900L)
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(older, newer), "LAST_READ"))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `added time key puts newer added first`() {
        val old = book("a", addedTime = 100L)
        val fresh = book("b", addedTime = 900L)
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(old, fresh), "ADDED_TIME"))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `title key sorts by title ascending`() {
        val z = book("a", title = "B-title")
        val c = book("b", title = "A-title")
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(z, c), "TITLE"))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `author key sorts by author ascending`() {
        val au = book("a", author = "author-b")
        val ai = book("b", author = "author-a")
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(au, ai), "AUTHOR"))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `empty book list yields empty shelf state`() {
        val outcome = ShelfSortPlanner.plan(emptyList(), "LAST_READ")
        assertEquals(ShelfSortOutcome.EmptyShelf, outcome)
    }

    @Test
    fun `unknown mode name yields invalid mode state and keeps raw name`() {
        val outcome = ShelfSortPlanner.plan(listOf(book("a")), "NOT_A_MODE")
        assertTrue(outcome is ShelfSortOutcome.InvalidMode)
        val invalid = outcome as ShelfSortOutcome.InvalidMode
        assertEquals("NOT_A_MODE", invalid.modeName)
        assertTrue(invalid.reason.isNotBlank())
    }

    @Test
    fun `null last read time falls to tail even in descending order`() {
        val missing = book("a", lastReadTime = null)
        val middle = book("b", lastReadTime = 500L)
        val newest = book("c", lastReadTime = 900L)
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(missing, middle, newest), "LAST_READ"))
        assertEquals(listOf("c", "b", "a"), sorted)
    }

    @Test
    fun `blank title falls to tail`() {
        val blank = book("a", title = "   ")
        val first = book("b", title = "A-title")
        val second = book("c", title = "B-title")
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(blank, second, first), "TITLE"))
        assertEquals(listOf("b", "c", "a"), sorted)
    }

    @Test
    fun `all keys tied keeps original input order`() {
        val first = book("a", lastReadTime = 500L, author = "同作者")
        val second = book("b", lastReadTime = 500L, author = "同作者")
        val third = book("c", lastReadTime = 500L, author = "同作者")
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(first, second, third), "LAST_READ"))
        assertEquals(listOf("a", "b", "c"), sorted)
    }

    @Test
    fun `over capacity yields over capacity outcome with count and limit`() {
        val books = List(ShelfSortPlanner.MAX_ENTRIES + 1) { book(id = "b$it") }
        val outcome = ShelfSortPlanner.plan(books, "LAST_READ")
        assertTrue(outcome is ShelfSortOutcome.OverCapacity)
        val over = outcome as ShelfSortOutcome.OverCapacity
        assertEquals(ShelfSortPlanner.MAX_ENTRIES + 1, over.entryCount)
        assertEquals(ShelfSortPlanner.MAX_ENTRIES, over.limit)
    }

    @Test
    fun `null added time falls to tail on added time key`() {
        val missing = book("a", addedTime = null)
        val older = book("b", addedTime = 100L)
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(missing, older), "ADDED_TIME"))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `blank author falls to tail on author key`() {
        val blank = book("a", author = "  ")
        val first = book("b", author = "author-a")
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(blank, first), "AUTHOR"))
        assertEquals(listOf("b", "a"), sorted)
    }

    @Test
    fun `plan does not mutate input list`() {
        val books = listOf(
            book("a", lastReadTime = 100L),
            book("b", lastReadTime = 900L),
            book("c", lastReadTime = 500L),
        )
        val before = books.map { it.id }
        ShelfSortPlanner.plan(books, "LAST_READ")
        assertEquals(before, books.map { it.id })
    }

    @Test
    fun `repeated runs on same input produce identical sequence`() {
        val books = listOf(
            book("a", lastReadTime = 500L, author = "author-b"),
            book("b", lastReadTime = 500L, author = "author-a"),
            book("c", lastReadTime = 100L, author = "author-a"),
        )
        val first = idsOf(ShelfSortPlanner.plan(books, "LAST_READ"))
        val second = idsOf(ShelfSortPlanner.plan(books, "LAST_READ"))
        assertEquals(first, second)
    }

    @Test
    fun `trace records missing time and blank title counts`() {
        val books = listOf(
            book("a", lastReadTime = null, title = "正常标题"),
            book("b", lastReadTime = 500L, title = "   "),
            book("c", lastReadTime = 700L, title = "另一标题"),
        )
        val outcome = ShelfSortPlanner.plan(books, "LAST_READ")
        val sorted = outcome as ShelfSortOutcome.Sorted
        assertEquals(3, sorted.trace.inputCount)
        assertEquals(3, sorted.trace.outputCount)
        assertEquals(1, sorted.trace.missingTimeCount)
        assertEquals(1, sorted.trace.blankTitleCount)
        assertEquals("LAST_READ", sorted.trace.modeName)
    }

    @Test
    fun `single entry sorted trace matches input`() {
        val outcome = ShelfSortPlanner.plan(listOf(book("x")), "TITLE")
        val sorted = outcome as ShelfSortOutcome.Sorted
        assertEquals(1, sorted.trace.inputCount)
        assertEquals(1, sorted.trace.outputCount)
        assertEquals(0, sorted.trace.missingTimeCount)
        assertEquals(0, sorted.trace.blankTitleCount)
    }

    @Test
    fun `invalid mode with null name keeps empty raw name`() {
        val outcome = ShelfSortPlanner.plan(listOf(book("a")), null)
        assertTrue(outcome is ShelfSortOutcome.InvalidMode)
        val invalid = outcome as ShelfSortOutcome.InvalidMode
        assertEquals("", invalid.modeName)
    }

    @Test
    fun `over capacity rejects whole batch without producing sorted list`() {
        val books = List(ShelfSortPlanner.MAX_ENTRIES + 1) { book(id = "b$it") }
        val outcome = ShelfSortPlanner.plan(books, "TITLE")
        assertFalse(outcome is ShelfSortOutcome.Sorted)
    }

    @Test
    fun `two blank titles tie keeps original input order`() {
        val first = book("a", title = "  ")
        val second = book("b", title = " ")
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(first, second), "TITLE"))
        assertEquals(listOf("a", "b"), sorted)
    }

    @Test
    fun `both missing read time tie keeps original input order`() {
        val first = book("a", lastReadTime = null)
        val second = book("b", lastReadTime = null)
        val sorted = idsOf(ShelfSortPlanner.plan(listOf(first, second), "LAST_READ"))
        assertEquals(listOf("a", "b"), sorted)
    }
}
