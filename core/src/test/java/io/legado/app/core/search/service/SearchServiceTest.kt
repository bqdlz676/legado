package io.legado.app.core.search.service

import io.legado.app.core.search.index.InvertedIndex
import io.legado.app.core.search.index.SearchDoc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 服务层单测：端到端检索、建议前缀、历史队列、统计零结果率。纯 JVM，只用 org.junit。
 */
class SearchServiceTest {

    private fun doc(id: String, text: String, bookId: String = "book-1", chapter: Int = 0) =
        SearchDoc(id = id, bookId = bookId, chapterIndex = chapter, text = text)

    /** 构造服务：倒排表与文档表由服务内部挂接。 */
    private fun service(vararg docs: SearchDoc): SearchService {
        val svc = SearchService(InvertedIndex(), mutableMapOf())
        docs.forEach(svc::index)
        return svc
    }

    // ── 端到端检索 ────────────────────────────────────────

    /** 索引后的文档能被原始串搜到：链路断在解析 / 求值 / 任一环都会落空。 */
    @Test
    fun `search finds indexed doc end to end`() {
        val svc = service(
            doc("d1", "松风入耳来"),
            doc("d2", "云起天边"),
        )
        val hits = svc.search("松风")
        assertEquals(listOf("d1"), hits.map { it.docId })
    }

    /** 命中结果带片段与高亮。 */
    @Test
    fun `hit carries snippet and highlights`() {
        val svc = service(doc("d1", "松风入耳来"))
        val hit = svc.search("松风").first()
        assertTrue(hit.snippet.isNotEmpty())
        assertTrue(hit.highlights.isNotEmpty())
    }

    /** 片段高亮不越界。 */
    @Test
    fun `hit highlights stay in snippet bounds`() {
        val svc = service(doc("d1", "松风入耳来"))
        val hit = svc.search("松风").first()
        for (range in hit.highlights) {
            assertTrue(range.first >= 0)
            assertTrue(range.last < hit.snippet.length)
        }
    }

    /** limit ≤ 0 回落 50：55 篇同文文档只回 50 条。 */
    @Test
    fun `limit nonpositive falls back to fifty`() {
        val docs = (1..55).map { doc("d$it", "月色满山头") }
        val svc = service(*docs.toTypedArray())
        assertEquals(50, svc.search("月色", limit = -1).size)
    }

    /** 同一 docId 重复索引不产出重复命中。 */
    @Test
    fun `search dedupes same doc id`() {
        val svc = service(doc("d1", "松风入耳来"))
        svc.index(doc("d1", "松风入耳来"))
        val hits = svc.search("松风")
        assertEquals(1, hits.size)
    }

    /** 摘除后检索不再命中。 */
    @Test
    fun `unindexed doc disappears from search`() {
        val svc = service(doc("d1", "松风入耳来"), doc("d2", "云起天边"))
        svc.unindex("d1")
        assertTrue(svc.search("松风").isEmpty())
    }

    // ── 前缀建议 ──────────────────────────────────────────

    /** 前缀匹配：只收以前缀开头的词。 */
    @Test
    fun `suggest matches by prefix`() {
        val vocab = listOf("松风", "松涛", "月色")
        assertEquals(listOf("松涛", "松风"), suggest("松", vocab))
    }

    /** limit 夹在 1..20：0 归 1，超大归 20。 */
    @Test
    fun `suggest limit is clamped between one and twenty`() {
        val vocab = (1..25).map { "词$it" }
        assertEquals(1, suggest("词", vocab, limit = 0).size)
        assertEquals(20, suggest("词", vocab, limit = 100).size)
    }

    /** 同形去重并按字典序。 */
    @Test
    fun `suggest dedupes and sorts lexically`() {
        val vocab = listOf("松风", "松风", "sōng", "松涛")
        val result = suggest("松", vocab)
        assertEquals(listOf("松涛", "松风"), result)
    }

    // ── 检索历史 ──────────────────────────────────────────

    /** 重复入队去重并前置。 */
    @Test
    fun `history push dedupes and moves to front`() {
        val history = SearchHistory()
        history.push("b")
        history.push("a")
        history.push("b")
        assertEquals(listOf("b", "a"), history.all())
    }

    /** 超容淘汰最旧（队尾）。 */
    @Test
    fun `history evicts oldest beyond capacity`() {
        val history = SearchHistory(capacity = 2)
        history.push("a")
        history.push("b")
        history.push("c")
        assertEquals(listOf("c", "b"), history.all())
    }

    /** clear 后历史为空。 */
    @Test
    fun `history clear empties entries`() {
        val history = SearchHistory()
        history.push("a")
        history.clear()
        assertTrue(history.all().isEmpty())
    }

    // ── 统计 ──────────────────────────────────────────────

    /** 无查询时零结果率为 0f，不产 NaN。 */
    @Test
    fun `zero rate is zero without queries`() {
        val recorder = SearchAnalyticsRecorder()
        assertEquals(0f, recorder.zeroRate(), 1e-6f)
        assertTrue(!recorder.zeroRate().isNaN())
    }

    /** 零结果率 = 零结果次数 / 查询次数。 */
    @Test
    fun `zero rate divides zero results by queries`() {
        val recorder = SearchAnalyticsRecorder()
        recorder.bump(queries = 4, hits = 6, zeroResult = 1)
        assertEquals(0.25f, recorder.zeroRate(), 1e-6f)
    }

    /** 统计快照可合并，分量相加。 */
    @Test
    fun `analytics merge adds components`() {
        val recorder = SearchAnalyticsRecorder()
        recorder.bump(queries = 2, hits = 3, zeroResult = 1)
        val merged = recorder.merge(SearchAnalytics(queries = 3, hits = 4, zeroResult = 2))
        assertEquals(5, merged.queries)
        assertEquals(7, merged.hits)
        assertEquals(3, merged.zeroResult)
    }
}
