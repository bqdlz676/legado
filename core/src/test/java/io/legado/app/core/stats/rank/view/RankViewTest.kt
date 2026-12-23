package io.legado.app.core.stats.rank.view

import io.legado.app.core.stats.rank.agg.BookStat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * view 子包单测：行展示串、分页兜底、空榜兜底、两期差异三类。
 * 纯 JVM；只用 org.junit；时间用纪元毫秒常量，不读系统钟。编译与执行留待云端 CI。
 */
class RankViewTest {

    private fun stat(
        bookId: String,
        chars: Long,
        progress: Int,
        name: String = bookId,
        readMs: Long = 0L,
    ) = BookStat.create(bookId, name, chars, 1_000L, readMs, progress)

    private fun rows(n: Int): List<RankRow> =
        (1..n).map { RankRow.from(stat("b$it", 100L, it), it) }

    // ---- RankRow 展示串 ----

    @Test
    fun `不足万字展示整字串`() {
        val row = RankRow.from(stat("b1", 320, 70), 1)
        assertEquals("320 字", row.charsText)
    }

    @Test
    fun `过万字数折万字展示`() {
        val row = RankRow.from(stat("b1", 12_345, 70), 1)
        assertEquals("1.2 万字", row.charsText)
    }

    @Test
    fun `进度展示串带百分号`() {
        val row = RankRow.from(stat("b1", 320, 70), 1)
        assertEquals("70%", row.progressText)
    }

    @Test
    fun `空名兜底为未命名`() {
        val row = RankRow.from(stat("b1", 320, 70, name = "   "), 1)
        assertEquals("未命名", row.bookName)
    }

    // ---- RankPage 分页 ----

    @Test
    fun `末页不足一页照出`() {
        val page = RankPage.paginate(rows(23), 20, 2)
        assertEquals(2, page.pageCount)
        assertEquals(3, page.rows.size)
        assertFalse(page.hasMore)
    }

    @Test
    fun `页宽非正回退默认页宽`() {
        val page = RankPage.paginate(rows(23), 0, 1)
        assertEquals(2, page.pageCount)
        assertEquals(20, page.rows.size)
    }

    @Test
    fun `页码越界回末页`() {
        val page = RankPage.paginate(rows(23), 20, 99)
        assertEquals(2, page.pageIndex)
        assertEquals(3, page.rows.size)
    }

    @Test
    fun `空榜分页总页数为零`() {
        val page = RankPage.paginate(emptyList(), 20, 1)
        assertEquals(0, page.pageCount)
        assertTrue(page.rows.isEmpty())
    }

    // ---- RankEmpty 兜底 ----

    @Test
    fun `空榜兜底三字段恒非空`() {
        val empty = RankEmpty.of()
        assertTrue(empty.title.isNotBlank())
        assertTrue(empty.hint.isNotBlank())
        assertTrue(empty.action.isNotBlank())
    }

    // ---- RankDiff 两类比对 ----

    @Test
    fun `本期新进入榜`() {
        val prev = listOf(stat("a", 100, 30), stat("b", 80, 20))
        val curr = listOf(stat("a", 100, 30), stat("b", 80, 20), stat("c", 60, 10))
        val diff = RankDiff.diff(prev, curr)
        assertEquals(1, diff.entered.size)
        assertEquals("c", diff.entered.first().bookId)
        assertTrue(diff.dropped.isEmpty())
    }

    @Test
    fun `本期掉榜`() {
        val prev = listOf(stat("a", 100, 30), stat("b", 80, 20), stat("c", 60, 10))
        val curr = listOf(stat("a", 100, 30), stat("b", 80, 20))
        val diff = RankDiff.diff(prev, curr)
        assertEquals(1, diff.dropped.size)
        assertEquals("c", diff.dropped.first().bookId)
        assertTrue(diff.entered.isEmpty())
    }

    @Test
    fun `名次变化记录升降与 delta`() {
        val prev = listOf(stat("a", 100, 30), stat("b", 80, 20))
        val curr = listOf(stat("b", 80, 20), stat("a", 100, 30))
        val diff = RankDiff.diff(prev, curr)
        assertEquals(2, diff.moved.size)
        val a = diff.moved.first { it.bookId == "a" }
        val b = diff.moved.first { it.bookId == "b" }
        assertEquals(1, a.fromRank)
        assertEquals(2, a.toRank)
        assertEquals(-1, a.delta)
        assertEquals(2, b.fromRank)
        assertEquals(1, b.toRank)
        assertEquals(1, b.delta)
    }

    @Test
    fun `两期一致三类差异均空`() {
        val prev = listOf(stat("a", 100, 30), stat("b", 80, 20))
        val diff = RankDiff.diff(prev, prev)
        assertTrue(diff.entered.isEmpty())
        assertTrue(diff.dropped.isEmpty())
        assertTrue(diff.moved.isEmpty())
    }
}
