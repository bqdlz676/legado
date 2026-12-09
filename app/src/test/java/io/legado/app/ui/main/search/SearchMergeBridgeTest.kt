package io.legado.app.ui.main.search

import io.legado.app.core.host.searchmerge.MergeEntry
import io.legado.app.core.host.searchmerge.MergeMark
import io.legado.app.core.host.searchmerge.MergeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 同书多源归并桥接行为单测：经 [SearchMergeBridge] 对 core 归并状态机做断言。
 * 断言对象为书目列表 / 副本计数 / 来源数 / 状态枚举，数值按 core 实现真实输出
 * 手算得出，改坏行为即变红，不做子串放宽。
 */
class SearchMergeBridgeTest {

    private fun entry(
        id: String,
        title: String = "标题",
        author: String = "作者",
        description: String? = "简介",
        source: String = "s1",
    ) = MergeEntry(bookId = id, title = title, author = author, description = description, source = source)

    private fun seeded(entries: List<MergeEntry>): SearchMergeBridge {
        val bridge = SearchMergeBridge()
        bridge.dataReady(entries)
        return bridge
    }

    @Test
    fun `same book merges into one with two sources`() {
        val bridge = seeded(listOf(entry("x", source = "s1"), entry("x", source = "s2")))
        val report = bridge.compile().report
        assertEquals(1, report.books.size)
        assertEquals(1, report.books[0].copyCount)
        assertEquals(2, report.books[0].sourceCount)
        assertEquals(1, report.copies)
    }

    @Test
    fun `canonical picks the fullest entry`() {
        val report = seeded(
            listOf(
                entry("x", title = "甲", author = "", description = null, source = "s1"),
                entry("x", title = "乙", author = "乙", description = "乙", source = "s2"),
            ),
        ).compile().report
        assertEquals("s2", report.books[0].canonical.source)
        assertEquals(2, report.books[0].sourceCount)
    }

    @Test
    fun `tie fullness picks longer description`() {
        val report = seeded(
            listOf(
                entry("x", description = "短", source = "s1"),
                entry("x", description = "长得多的简介", source = "s2"),
            ),
        ).compile().report
        assertEquals("s2", report.books[0].canonical.source)
    }

    @Test
    fun `tie fullness and length picks source asc`() {
        val report = seeded(
            listOf(
                entry("x", description = "同", source = "b"),
                entry("x", description = "同", source = "a"),
            ),
        ).compile().report
        assertEquals("a", report.books[0].canonical.source)
    }

    @Test
    fun `distinct books stay separate and sort by id`() {
        val report = seeded(listOf(entry("b"), entry("a"))).compile().report
        assertEquals(listOf("a", "b"), report.books.map { it.bookId })
    }

    @Test
    fun `copies accumulate across books`() {
        val report = seeded(
            listOf(entry("x", source = "s1"), entry("x", source = "s2"), entry("y", source = "s1")),
        ).compile().report
        assertEquals(2, report.books.size)
        assertEquals(1, report.copies)
    }

    @Test
    fun `empty source goes to empty stage`() {
        val bridge = seeded(emptyList())
        val result = bridge.compile()
        assertEquals(MergeMark.EmptySource, result.mark)
        assertEquals(MergeStage.Empty, bridge.stage())
        assertTrue(result.report.books.isEmpty())
    }

    @Test
    fun `blank book id is filtered and degrades`() {
        val bridge = seeded(listOf(entry("  "), entry("a")))
        val result = bridge.compile()
        assertEquals(MergeMark.Degraded, result.mark)
        assertEquals(MergeStage.Degraded, bridge.stage())
        assertEquals(1, result.report.books.size)
    }

    @Test
    fun `blank source is filtered and degrades`() {
        val bridge = seeded(listOf(entry("a", source = ""), entry("b", source = "s1")))
        val result = bridge.compile()
        assertEquals(MergeMark.Degraded, result.mark)
        assertEquals(1, result.report.books.size)
    }

    @Test
    fun `all invalid entries fail`() {
        val bridge = seeded(listOf(entry(""), entry(" ", source = " ")))
        val result = bridge.compile()
        assertEquals(MergeMark.Invalid, result.mark)
        assertEquals(MergeStage.Failed, bridge.stage())
        assertTrue(result.report.books.isEmpty())
    }

    @Test
    fun `reset clears report`() {
        val bridge = seeded(listOf(entry("a")))
        bridge.compile()
        bridge.reset()
        assertTrue(bridge.report().books.isEmpty())
        assertEquals(MergeStage.Empty, bridge.stage())
    }

    @Test
    fun `single entry has zero copies and one source`() {
        val book = seeded(listOf(entry("a"))).compile().report.books[0]
        assertEquals(0, book.copyCount)
        assertEquals(1, book.sourceCount)
    }

    @Test
    fun `stats bucket counts`() {
        val bridge = seeded(
            listOf(entry("x", source = "s1"), entry("x", source = "s2"), entry(" ")),
        )
        bridge.compile()
        val snapshot = bridge.stats().snapshot()
        assertEquals(2, snapshot["entries"])
        assertEquals(1, snapshot["books"])
        assertEquals(1, snapshot["copies"])
        assertEquals(2, snapshot["sources"])
        assertEquals(1, snapshot["invalid"])
    }
}
