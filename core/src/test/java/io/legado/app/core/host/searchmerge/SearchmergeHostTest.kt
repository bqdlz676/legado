package io.legado.app.core.host.searchmerge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** searchmerge 同书多源归并纯 JVM 单测；纯函数入参，断言均为具体值。 */
class SearchmergeHostTest {

    private fun entry(
        id: String,
        title: String = "标题",
        author: String = "作者",
        description: String? = "简介",
        source: String = "s1",
    ) = MergeEntry(bookId = id, title = title, author = author, description = description, source = source)

    private fun seededHost(entries: List<MergeEntry>): SearchmergeHost {
        val host = SearchmergeHost()
        host.accept(MergeEvent.DataReady(entries))
        return host
    }

    @Test
    fun `same book merges into one with two sources`() {
        val host = seededHost(
            listOf(entry("x", source = "s1"), entry("x", source = "s2")),
        )
        val report = host.accept(MergeEvent.Compile).report
        assertEquals(1, report.books.size)
        assertEquals(1, report.books[0].copyCount)
        assertEquals(2, report.books[0].sourceCount)
        assertEquals(1, report.copies)
    }

    @Test
    fun `canonical picks the fullest entry`() {
        val report = seededHost(
            listOf(
                entry("x", title = "甲", author = "", description = null, source = "s1"),
                entry("x", title = "乙", author = "乙", description = "乙", source = "s2"),
            ),
        ).accept(MergeEvent.Compile).report
        val book = report.books[0]
        assertEquals("s2", book.canonical.source)
        assertEquals(2, book.sourceCount)
    }

    @Test
    fun `tie fullness picks longer description`() {
        val report = seededHost(
            listOf(
                entry("x", description = "短", source = "s1"),
                entry("x", description = "长得多的简介", source = "s2"),
            ),
        ).accept(MergeEvent.Compile).report
        assertEquals("s2", report.books[0].canonical.source)
    }

    @Test
    fun `tie fullness and length picks source asc`() {
        val report = seededHost(
            listOf(
                entry("x", description = "同", source = "b"),
                entry("x", description = "同", source = "a"),
            ),
        ).accept(MergeEvent.Compile).report
        assertEquals("a", report.books[0].canonical.source)
    }

    @Test
    fun `distinct books stay separate and sort by id`() {
        val report = seededHost(
            listOf(entry("b"), entry("a")),
        ).accept(MergeEvent.Compile).report
        assertEquals(listOf("a", "b"), report.books.map { it.bookId })
    }

    @Test
    fun `copies accumulate across books`() {
        val report = seededHost(
            listOf(entry("x", source = "s1"), entry("x", source = "s2"), entry("y", source = "s1")),
        ).accept(MergeEvent.Compile).report
        assertEquals(2, report.books.size)
        assertEquals(1, report.copies)
    }

    @Test
    fun `empty source goes to empty stage`() {
        val host = seededHost(emptyList())
        val result = host.accept(MergeEvent.Compile)
        assertEquals(MergeMark.EmptySource, result.mark)
        assertEquals(MergeStage.Empty, host.stage())
        assertTrue(result.report.books.isEmpty())
    }

    @Test
    fun `blank book id is filtered and degrades`() {
        val host = seededHost(listOf(entry("  "), entry("a")))
        val result = host.accept(MergeEvent.Compile)
        assertEquals(MergeMark.Degraded, result.mark)
        assertEquals(MergeStage.Degraded, host.stage())
        assertEquals(1, result.report.books.size)
    }

    @Test
    fun `blank source is filtered and degrades`() {
        val host = seededHost(listOf(entry("a", source = ""), entry("b", source = "s1")))
        val result = host.accept(MergeEvent.Compile)
        assertEquals(MergeMark.Degraded, result.mark)
        assertEquals(1, result.report.books.size)
    }

    @Test
    fun `all invalid entries fail`() {
        val host = seededHost(listOf(entry(""), entry(" ", source = " ")))
        val result = host.accept(MergeEvent.Compile)
        assertEquals(MergeMark.Invalid, result.mark)
        assertEquals(MergeStage.Failed, host.stage())
        assertTrue(result.report.books.isEmpty())
    }

    @Test
    fun `reset clears report`() {
        val host = seededHost(listOf(entry("a")))
        host.accept(MergeEvent.Compile)
        host.accept(MergeEvent.Reset)
        assertTrue(host.report().books.isEmpty())
        assertEquals(MergeStage.Empty, host.stage())
    }

    @Test
    fun `single entry has zero copies and one source`() {
        val book = seededHost(listOf(entry("a"))).accept(MergeEvent.Compile).report.books[0]
        assertEquals(0, book.copyCount)
        assertEquals(1, book.sourceCount)
    }

    @Test
    fun `stats bucket counts`() {
        val host = seededHost(
            listOf(entry("x", source = "s1"), entry("x", source = "s2"), entry(" ")),
        )
        host.accept(MergeEvent.Compile)
        val s = host.stats().snapshot()
        assertEquals(2, s["entries"])
        assertEquals(1, s["books"])
        assertEquals(1, s["copies"])
        assertEquals(2, s["sources"])
        assertEquals(1, s["invalid"])
    }

    // 主路径：merge 纯函数直调，两本不同书各归并为一条。
    @Test
    fun `merge pure function groups two distinct books`() {
        val host = SearchmergeHost()
        val report = host.merge(listOf(entry("a"), entry("b")))
        assertEquals(2, report.books.size)
        assertEquals(listOf("a", "b"), report.books.map { it.bookId })
    }

    // 边界：空条目归并回空报告，副本总数为零。
    @Test
    fun `merge empty entries returns empty report`() {
        val host = SearchmergeHost()
        val report = host.merge(emptyList())
        assertTrue(report.books.isEmpty())
        assertEquals(0, report.copies)
    }
}
