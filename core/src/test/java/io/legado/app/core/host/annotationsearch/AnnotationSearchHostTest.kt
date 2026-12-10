package io.legado.app.core.host.annotationsearch

import io.legado.app.core.host.annotationsearch.AnnoRow
import io.legado.app.core.host.annotationsearch.AnnotationSearchEvent
import io.legado.app.core.host.annotationsearch.AnnotationSearchHost
import io.legado.app.core.host.annotationsearch.AnnotationSearchMark
import io.legado.app.core.host.annotationsearch.AnnotationSearchStage
import io.legado.app.core.host.annotationsearch.AnnotationSearchStats
import io.legado.app.core.host.annotationsearch.SearchField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * annotationsearch 批注检索状态机纯 JVM 单测。
 *
 * 判据回源派单 W-405 §C：关键词归一化、分字段匹配、TEXT 优先排序、
 * hits 恒等于结果条数、空结果仍 Ready、四态显式。断言按列表全等比对，改坏即红。
 */
class AnnotationSearchHostTest {

    private fun row(
        id: String,
        bookTitle: String,
        text: String,
        note: String,
    ) = AnnoRow(id, bookTitle, text, note)

    private fun seededHost(): AnnotationSearchHost {
        val host = AnnotationSearchHost()
        host.accept(
            AnnotationSearchEvent.DataReady(
                listOf(
                    row("a1", "边城", "沅水边上的城", "山水意境"),
                    row("a2", "呐喊", "狂人日记", "礼教批判"),
                    row("a3", "边城", "翠翠的等待", "渡口黄昏"),
                    row("a4", "文选", "Apple Note", "英文例句"),
                ),
            ),
        )
        return host
    }

    // §C 判据 2 · TEXT 字段只匹配正文列。
    @Test
    fun `text field matches text column`() {
        val host = seededHost()
        val result = host.accept(AnnotationSearchEvent.Search("沅水", SearchField.TEXT))
        assertEquals(SearchField.TEXT, result.state.field)
        assertEquals(listOf("a1"), result.state.rows.map { it.id })
        assertEquals(1, result.state.hits)
    }

    // §C 判据 2 · NOTE 字段只匹配笔记列。
    @Test
    fun `note field matches note column`() {
        val host = seededHost()
        val result = host.accept(AnnotationSearchEvent.Search("礼教", SearchField.NOTE))
        assertEquals(listOf("a2"), result.state.rows.map { it.id })
    }

    // §C 判据 2 · BOOK 字段只匹配书名列。
    @Test
    fun `book field matches book title column`() {
        val host = seededHost()
        val result = host.accept(AnnotationSearchEvent.Search("边城", SearchField.BOOK))
        assertEquals(listOf("a1", "a3"), result.state.rows.map { it.id })
    }

    // §C 判据 1 · 关键词首尾去空白、连续空格折叠；快照内保留归一化形态。
    @Test
    fun `keyword trims and collapses spaces`() {
        val host = seededHost()
        val result = host.accept(AnnotationSearchEvent.Search("  沅  水  ", SearchField.TEXT))
        assertEquals("沅 水", result.state.keyword)
        // 归一后保留内部单空格「沅 水」，子串匹配要求正文含同形空格；a1 正文「沅水边上的城」无空格，不命中（AnnotationSearchHost:132/:135）。
        assertEquals(emptyList<String>(), result.state.rows.map { it.id })
    }

    // §C 判据 1 · 匹配大小写不敏感。
    @Test
    fun `match is case insensitive`() {
        val host = seededHost()
        val result = host.accept(AnnotationSearchEvent.Search("apple", SearchField.TEXT))
        assertEquals(listOf("a4"), result.state.rows.map { it.id })
    }

    // §C 判据 1 · 归一化后为空：不过滤，全量回显，计 normalized。
    @Test
    fun `blank keyword returns all rows and counts normalized`() {
        val host = seededHost()
        val result = host.accept(AnnotationSearchEvent.Search("   ", SearchField.TEXT))
        assertEquals(AnnotationSearchMark.NORMALIZED, result.mark)
        assertEquals(4, result.state.hits)
        assertEquals(4, result.state.rows.size)
        assertEquals(1, host.stats().normalized)
    }

    // §C 判据 3 · 命中结果 TEXT 命中者优先于 NOTE 命中者，计 ordered。
    @Test
    fun `text hits ordered before note hits`() {
        val host = AnnotationSearchHost()
        host.accept(
            AnnotationSearchEvent.DataReady(
                listOf(
                    row("q1", "甲书", "寻常段落", "松风入目"),
                    row("q2", "乙书", "松风过耳", "松风又起"),
                ),
            ),
        )
        val result = host.accept(AnnotationSearchEvent.Search("松风", SearchField.NOTE))
        assertEquals(listOf("q2", "q1"), result.state.rows.map { it.id })
        assertEquals(1, host.stats().ordered)
    }

    // §C 判据 4 · hits 恒等于结果条数。
    @Test
    fun `hits always equals result count`() {
        val host = seededHost()
        host.accept(AnnotationSearchEvent.Search("边城", SearchField.BOOK))
        assertEquals(host.state().rows.size, host.state().hits)
        host.accept(AnnotationSearchEvent.Search("不存在的词", SearchField.TEXT))
        assertEquals(0, host.state().rows.size)
        assertEquals(0, host.state().hits)
    }

    // §C 判据 5 · 无结果仍是 Ready，hits = 0，不落 Failed。
    @Test
    fun `no result stays ready with zero hits`() {
        val host = seededHost()
        val result = host.accept(AnnotationSearchEvent.Search("不存在的词xyz", SearchField.TEXT))
        assertEquals(AnnotationSearchStage.Ready, host.stage())
        assertEquals(0, result.state.hits)
        assertTrue(result.state.rows.isEmpty())
    }

    // §C 判据 · Clear 清空检索条件，回显全部源数据。
    @Test
    fun `clear restores all source rows`() {
        val host = seededHost()
        host.accept(AnnotationSearchEvent.Search("礼教", SearchField.NOTE))
        val result = host.accept(AnnotationSearchEvent.Clear)
        assertEquals(4, result.state.rows.size)
        assertEquals(4, result.state.hits)
        assertEquals("", result.state.keyword)
    }

    // §C 判据 6 · 无源数据为 Empty；DataReady 后进入 Ready。
    @Test
    fun `empty source yields empty stage and data ready fills it`() {
        val host = AnnotationSearchHost()
        assertEquals(AnnotationSearchStage.Empty, host.stage())
        host.accept(AnnotationSearchEvent.DataReady(listOf(row("x1", "丙书", "正文", "笔记"))))
        assertEquals(AnnotationSearchStage.Ready, host.stage())
    }

    // §C 判据 6 · Reset 清空源数据，回到 Empty。
    @Test
    fun `reset clears source back to empty`() {
        val host = seededHost()
        host.accept(AnnotationSearchEvent.Reset)
        assertEquals(AnnotationSearchStage.Empty, host.stage())
        assertTrue(host.state().rows.isEmpty())
        assertEquals(0, host.state().hits)
    }

    // §C 判据 6 · 发生过归一化搜索后进 Degraded。
    @Test
    fun `degraded stage after normalized search`() {
        val host = seededHost()
        host.accept(AnnotationSearchEvent.Search("\t", SearchField.BOOK))
        assertEquals(AnnotationSearchStage.Degraded, host.stage())
    }

    // 对账：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = seededHost()
        host.accept(AnnotationSearchEvent.Search("边城", SearchField.BOOK))
        val stats = host.stats()
        assertEquals(0, stats.clamped)
        assertFalse(AnnotationSearchStats.Empty === stats)
        assertEquals(0, AnnotationSearchStats.Empty.snapshot()["normalized"])
        assertTrue(stats.snapshot().containsKey("ordered"))
    }

    // 边界：无源数据上直接检索，不落 Failed，hits = 0，仍为 Empty。
    @Test
    fun `search on empty source yields zero hits and empty stage`() {
        val host = AnnotationSearchHost()
        val result = host.accept(AnnotationSearchEvent.Search("边城", SearchField.TEXT))
        assertEquals(AnnotationSearchStage.Empty, host.stage())
        assertEquals(0, result.state.hits)
        assertTrue(result.state.rows.isEmpty())
        assertEquals(AnnotationSearchMark.OK, result.mark)
    }

    // 边界：二次 DataReady 整体替换源数据，旧行不残留。
    @Test
    fun `data ready replaces previous source`() {
        val host = seededHost()
        host.accept(
            AnnotationSearchEvent.DataReady(
                listOf(row("n1", "新书", "新正文", "新笔记"))
            ),
        )
        assertEquals(1, host.state().rows.size)
        assertEquals("n1", host.state().rows.first().id)
        assertEquals(AnnotationSearchStage.Ready, host.stage())
    }
}
