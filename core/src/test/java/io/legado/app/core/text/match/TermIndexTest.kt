package io.legado.app.core.text.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TermIndex] 门面单测：中文重叠词、空边界、最长优先与 kind 裁决、预算截断、
 * 构建后不可变性、万级词条规模时限。
 */
class TermIndexTest {

    private fun index(
        vararg rows: Triple<String, String, TermDictionary.TermKind>,
        budget: MatchBudget = MatchBudget.Default,
    ): TermIndex {
        val entries = rows.map { (id, term, kind) ->
            TermDictionary.ResolvedTerm(
                termId = id,
                term = term,
                folded = TermDictionary.fold(term),
                kind = kind,
            )
        }
        return TermIndex.build(entries, budget)
    }

    /** ②中文重叠词：中国 / 中国人 / 人民，原始命中区间与文本对齐。 */
    @Test
    fun `chinese overlapping terms emit aligned spans`() {
        val idx = index(
            Triple("cn", "中国", TermDictionary.TermKind.PLACE),
            Triple("cny", "中国人", TermDictionary.TermKind.PLACE),
            Triple("ppl", "人民", TermDictionary.TermKind.PLACE),
        )
        val hits = idx.scan("中国人").associateBy { it.termId }
        assertEquals(0 to 2, hits.getValue("cn").let { it.start to it.end })
        assertEquals(0 to 3, hits.getValue("cny").let { it.start to it.end })

        val hits2 = idx.scan("中国人民").associateBy { it.termId }
        assertEquals(0 to 2, hits2.getValue("cn").let { it.start to it.end })
        assertEquals(2 to 4, hits2.getValue("ppl").let { it.start to it.end })
    }

    /** ②最长优先：「中国人」压住「中国」，裁决后只剩长词条。 */
    @Test
    fun `longest first keeps longer chinese term`() {
        val idx = index(
            Triple("cn", "中国", TermDictionary.TermKind.PLACE),
            Triple("cny", "中国人", TermDictionary.TermKind.PLACE),
        )
        val winners = idx.scanLongestFirst("中国人")
        assertEquals(listOf("cny"), winners.map { it.termId })
    }

    /** ⑤门面裁决：等长同形跨 kind，典故胜出，人物进 suppressed。 */
    @Test
    fun `facade resolves equal span by kind priority`() {
        val idx = index(
            Triple("p", "青莲", TermDictionary.TermKind.PERSON),
            Triple("a", "青莲", TermDictionary.TermKind.ALLUSION),
        )
        val outcome = idx.mergeOutcome("青莲")
        assertEquals("a", outcome.hits.first().termId)
        assertEquals("p", outcome.suppressed.first().termId)
        assertFalse(outcome.truncated)
    }

    /** ④空词典：任何文本返回空列表，不抛。 */
    @Test
    fun `empty index scan returns empty list`() {
        val idx = index()
        assertTrue(idx.scan(" anything 中国 ").isEmpty())
        assertTrue(idx.scanLongestFirst(" anything ").isEmpty())
        assertEquals(0, idx.stats().termCount)
    }

    /** ④空文本：有词典也返回空列表。 */
    @Test
    fun `empty text returns empty list`() {
        val idx = index(Triple("x", "山", TermDictionary.TermKind.PLACE))
        assertTrue(idx.scan("").isEmpty())
        assertTrue(idx.mergeOutcome("").hits.isEmpty())
        assertFalse(idx.mergeOutcome("").truncated)
    }

    /** ④全无命中：空结果且不标记截断。 */
    @Test
    fun `no match gives clean empty outcome`() {
        val idx = index(Triple("x", "山", TermDictionary.TermKind.PLACE))
        val outcome = idx.scanOutcome("水字旁")
        assertTrue(outcome.hits.isEmpty())
        assertTrue(outcome.suppressed.isEmpty())
        assertFalse(outcome.truncated)
    }

    /** ⑥预算截断：命中数到上限即停，truncated=true，不超上限不补造。 */
    @Test
    fun `budget caps hit count and marks truncated`() {
        val idx = index(
            Triple("r", "人", TermDictionary.TermKind.PERSON),
            budget = MatchBudget(maxHits = 5, softLimitMillis = Long.MAX_VALUE),
        )
        val outcome = idx.scanOutcome("人人人人人人人人人")
        assertEquals(5, outcome.hits.size)
        assertTrue(outcome.truncated)
    }

    /** ⑦不可变性：同一索引二次扫描结果逐字段一致；内部表构造后只读。 */
    @Test
    fun `two scans on built index agree`() {
        val idx = index(
            Triple("a", "黄河", TermDictionary.TermKind.PLACE),
            Triple("b", "长江", TermDictionary.TermKind.PLACE),
        )
        val first = idx.scan("黄河长江黄河")
        val second = idx.scan("黄河长江黄河")
        assertEquals(first.map { it.toString() }, second.map { it.toString() })
        assertEquals(2, idx.stats().termCount)
        assertTrue(idx.stats().nodeCount >= 2)
        assertEquals(2, idx.stats().maxTermLength)
    }

    /** ⑧规模：1 万词条扫描 1 万字文本，时限放宽到 2s 防 CI 抖动误红。 */
    @Test
    fun `ten thousand terms scan ten thousand chars within two seconds`() {
        val entries = (0 until 10_000).map { i ->
            TermDictionary.ResolvedTerm(
                termId = "t$i",
                term = "条目编号$i",
                folded = "条目编号$i",
                kind = TermDictionary.TermKind.OBJECT,
            )
        }
        val idx = TermIndex.build(entries)
        val text = entries.first().term.repeat(2_000) + "山"
        val started = System.nanoTime()
        val hits = idx.scan(text)
        val elapsedMillis = (System.nanoTime() - started) / 1_000_000
        assertTrue("扫描耗时 ${elapsedMillis}ms 应 < 2000ms", elapsedMillis < 2_000)
        assertTrue(hits.isNotEmpty())
        assertEquals(10_000, idx.stats().termCount)
    }

    /** 简繁折叠扫描：繁体正文命中简体词条，下标仍按原文对齐。 */
    @Test
    fun `traditional text matches simplified dictionary term`() {
        val idx = index(Triple("g", "国", TermDictionary.TermKind.PLACE))
        val hits = idx.scan("中國")
        assertEquals(1, hits.size)
        assertEquals(1 to 2, hits.first().let { it.start to it.end })
    }
}
