package io.legado.app.core.host.searchresult

import io.legado.app.core.host.searchresult.Hit
import io.legado.app.core.host.searchresult.ResultEvent
import io.legado.app.core.host.searchresult.ResultMark
import io.legado.app.core.host.searchresult.ResultStage
import io.legado.app.core.host.searchresult.SearchResultHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 搜索结果分组分页状态机单测：逐条对照派单 §3 判据，断言均为具体值——改坏即变红。
 */
class SearchResultHostTest {

    private fun host() = SearchResultHost()

    private fun hit(book: String, chapter: Int, offset: Int, snippet: String = "s") =
        Hit(bookId = book, chapterIndex = chapter, offset = offset, snippet = snippet)

    private fun ready(vararg hits: Hit, titles: Map<String, String> = emptyMap()): SearchResultHost {
        val h = host()
        h.dispatch(ResultEvent.DataReady(hits.toList(), titles))
        return h
    }

    @Test
    fun `hits within group sorted by chapter then offset`() {
        val h = ready(
            hit("a", 2, 30),
            hit("a", 1, 50),
            hit("a", 1, 10),
        )
        val hits = h.state.groups.first().hits
        assertEquals(listOf(1 to 10, 1 to 50, 2 to 30), hits.map { it.chapterIndex to it.offset })
    }

    @Test
    fun `groups sorted by hit count desc then bookId lexical`() {
        val h = ready(
            hit("b", 0, 0),
            hit("a", 0, 0),
            hit("a", 1, 0),
        )
        assertEquals(listOf("a", "b"), h.state.groups.map { it.bookId })
    }

    @Test
    fun `equal hit count orders by bookId ascending`() {
        val h = ready(
            hit("b", 0, 0),
            hit("a", 0, 0),
        )
        assertEquals(listOf("a", "b"), h.state.groups.map { it.bookId })
    }

    @Test
    fun `next page advances when has more`() {
        val hits = (0 until 25).map { hit("a", it / 5, it) }
        val h = ready(*hits.toTypedArray())
        assertTrue(h.state.hasMore)
        h.dispatch(ResultEvent.NextPage)
        assertEquals(1, h.state.page)
        assertFalse(h.state.hasMore)
    }

    @Test
    fun `next page at end rejected and page unchanged`() {
        val hits = (0 until 25).map { hit("a", it / 5, it) }
        val h = ready(*hits.toTypedArray())
        h.dispatch(ResultEvent.NextPage)
        h.dispatch(ResultEvent.NextPage)
        assertEquals(ResultMark.REJECTED, h.lastMark)
        assertEquals("NO_MORE", h.lastHint)
        assertEquals(1, h.state.page)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `expand survives data ready recompute`() {
        val h = ready(hit("a", 0, 0))
        h.dispatch(ResultEvent.Expand("a"))
        h.dispatch(ResultEvent.DataReady(listOf(hit("a", 1, 1), hit("b", 0, 0)), emptyMap()))
        assertTrue(h.state.expanded.contains("a"))
    }

    @Test
    fun `collapse removes bookId`() {
        val h = ready(hit("a", 0, 0))
        h.dispatch(ResultEvent.Expand("a"))
        h.dispatch(ResultEvent.Collapse("a"))
        assertFalse(h.state.expanded.contains("a"))
    }

    @Test
    fun `negative chapter index hit discarded invalid`() {
        val h = ready(hit("a", -1, 0), hit("a", 0, 0))
        assertEquals(1, h.state.groups.first().hits.size)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ResultStage.Degraded, h.stage)
    }

    @Test
    fun `negative offset hit discarded invalid`() {
        val h = ready(hit("a", 0, -4), hit("a", 0, 0))
        assertEquals(1, h.state.groups.first().hits.size)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero hits empty with reason no hits`() {
        val h = ready()
        assertEquals(ResultStage.Empty, h.stage)
        assertEquals("NO_HITS", h.reason)
        assertFalse(h.state.hasMore)
        assertTrue(h.state.groups.isEmpty())
    }

    @Test
    fun `data missing failed carries reason`() {
        val h = ready(hit("a", 0, 0))
        h.dispatch(ResultEvent.DataMissing("source down"))
        assertEquals(ResultStage.Failed, h.stage)
        assertEquals("source down", h.reason)
    }

    @Test
    fun `duplicate hit deduped keeps one`() {
        val h = ready(
            hit("a", 1, 2),
            hit("a", 1, 2),
            hit("a", 1, 3),
        )
        assertEquals(2, h.state.groups.first().hits.size)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(ResultMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `invalid hit degrades stage while valid hits remain`() {
        val h = ready(hit("a", -2, 0), hit("a", 0, 0))
        assertEquals(ResultStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears groups expanded and page`() {
        val hits = (0 until 25).map { hit("a", it / 5, it) }
        val h = ready(*hits.toTypedArray())
        h.dispatch(ResultEvent.Expand("a"))
        h.dispatch(ResultEvent.NextPage)
        h.dispatch(ResultEvent.Reset)
        assertTrue(h.state.groups.isEmpty())
        assertTrue(h.state.expanded.isEmpty())
        assertEquals(0, h.state.page)
        assertFalse(h.state.hasMore)
        assertEquals(ResultStage.Empty, h.stage)
    }

    @Test
    fun `default page size twenty`() {
        val h = ready(hit("a", 0, 0))
        assertEquals(20, h.state.pageSize)
    }

    @Test
    fun `title falls back to bookId when absent`() {
        val h = ready(hit("b", 0, 0), titles = mapOf("a" to "甲书"))
        assertEquals("b", h.state.groups.first { it.bookId == "b" }.title)
    }

    // 主路径：一次成功填充计入 successCount，展开动作再累加一次。
    @Test
    fun `success count accumulates fill and expand`() {
        val h = ready(hit("a", 0, 0))
        h.dispatch(ResultEvent.Expand("a"))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：标题映射命中时取映射标题，不回退 bookId。
    @Test
    fun `mapped title wins over bookId`() {
        val h = ready(hit("a", 0, 0), titles = mapOf("a" to "甲书"))
        assertEquals("甲书", h.state.groups.first { it.bookId == "a" }.title)
    }
}
