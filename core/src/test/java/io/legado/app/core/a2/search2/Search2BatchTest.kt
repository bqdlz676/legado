package io.legado.app.core.a2.search2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * search2 三件（QueryScorer / PhraseMatcher / Search2Stats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：命中按字段词次乘权重；未登记字段缺省权重 1.0；短语另给固定加成；
 * 无命中返显式空表不是 null；非法输入落 invalid 兜底空集；得分夹到 [0,1]。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Search2BatchTest {

    private fun doc(id: String, title: String, body: String) =
        ScoredDoc(id, mapOf("title" to title, "body" to body))

    /** 正常：词次按字段累计，命中字段记入 fieldHits。 */
    @Test
    fun termHitCountsFieldOccurrences() {
        val result = QueryScorer.score(
            queryTerms = listOf("kotlin"),
            docs = listOf(doc("a", "kotlin kotlin", "无关文本")),
            fieldWeights = mapOf("title" to 1.0, "body" to 1.0),
            phrase = null,
        )
        assertEquals(1, result.hitCount)
        assertEquals(2, result.hits[0].fieldHits["title"])
        assertEquals(listOf("kotlin"), result.hits[0].matchedTerms)
    }

    /** 正常：高权重字段命中把文档排到低权重字段命中之前。 */
    @Test
    fun higherFieldWeightRanksAboveLowerWeight() {
        val result = QueryScorer.score(
            queryTerms = listOf("指南"),
            docs = listOf(
                doc("low", "无关", "指南"),
                doc("high", "指南", "无关"),
            ),
            fieldWeights = mapOf("title" to 0.5, "body" to 0.2),
            phrase = null,
        )
        assertEquals(listOf("high", "low"), result.hits.map { it.docId })
    }

    /** 边界：未登记字段按缺省权重 1.0 折算，不抛未知字段异常。 */
    @Test
    fun unregisteredFieldUsesDefaultWeight() {
        val result = QueryScorer.score(
            queryTerms = listOf("笔记"),
            docs = listOf(doc("a", "笔记", "无关")),
            fieldWeights = mapOf("body" to 1.0),
            phrase = null,
        )
        assertEquals(1, result.hitCount)
        assertTrue(result.hits[0].fieldHits.containsKey("title"))
    }

    /** 正常：短语完整出现时给固定加成并标 found。 */
    @Test
    fun phraseAddsBonusWhenPresent() {
        val digest = PhraseMatcher.digest(
            texts = listOf("kotlin 指南 入门"),
            phrase = "kotlin 指南",
        )
        assertTrue(digest.found)
        assertEquals(1, digest.overlap)
        assertEquals(0.15, digest.bonus, 1e-9)
    }

    /** 无命中：结果集为空表、hitCount 为 0，而不是 null。 */
    @Test
    fun noHitReturnsExplicitEmptyList() {
        val result = QueryScorer.score(
            queryTerms = listOf("火星"),
            docs = listOf(doc("a", "kotlin 指南", "java 入门")),
            fieldWeights = mapOf("title" to 1.0),
            phrase = null,
        )
        assertTrue(result.hits.isEmpty())
        assertEquals(0, result.hitCount)
        assertEquals(1, result.totalDocs)
    }

    /** 边界：查询词表为空，返空结果态并标 assumed，不算非法。 */
    @Test
    fun emptyQueryTermsReturnEmptyAssumed() {
        val result = QueryScorer.score(
            queryTerms = emptyList(),
            docs = listOf(doc("a", "kotlin", "java")),
            fieldWeights = mapOf("title" to 1.0),
            phrase = null,
        )
        assertEquals(Search2Verdict.Assumed, result.verdict)
        assertTrue(result.hits.isEmpty())
    }

    /** 非法输入：空白查询词判 invalid，兜底空集不抛异常。 */
    @Test
    fun blankTermIsInvalid() {
        val result = QueryScorer.score(
            queryTerms = listOf("   "),
            docs = listOf(doc("a", "kotlin", "java")),
            fieldWeights = mapOf("title" to 1.0),
            phrase = null,
        )
        assertEquals(Search2Verdict.Invalid, result.verdict)
        assertTrue(result.hits.isEmpty())
    }

    /** 非法输入：负字段权重判 invalid。 */
    @Test
    fun negativeWeightIsInvalid() {
        val result = QueryScorer.score(
            queryTerms = listOf("kotlin"),
            docs = listOf(doc("a", "kotlin", "java")),
            fieldWeights = mapOf("title" to -1.0),
            phrase = null,
        )
        assertEquals(Search2Verdict.Invalid, result.verdict)
        assertEquals(1, result.totalDocs)
    }

    /** 非法输入：文档标识空白判 invalid。 */
    @Test
    fun blankDocIdIsInvalid() {
        val result = QueryScorer.score(
            queryTerms = listOf("kotlin"),
            docs = listOf(ScoredDoc("  ", mapOf("title" to "kotlin"))),
            fieldWeights = mapOf("title" to 1.0),
            phrase = null,
        )
        assertEquals(Search2Verdict.Invalid, result.verdict)
    }

    /** 夹取：词次堆叠使得分越过上限，夹到上界并标 clamped。 */
    @Test
    fun overCapScoreClampedToUpperBound() {
        val result = QueryScorer.score(
            queryTerms = listOf("a"),
            docs = listOf(doc("a", "a a a a a", "无关")),
            fieldWeights = mapOf("title" to 1.0),
            phrase = null,
        )
        assertEquals(1.0, result.hits[0].score, 1e-9)
        assertEquals(Search2Verdict.Clamped, result.hits[0].verdict)
    }

    /** 正常：命中结果按得分降序排列。 */
    @Test
    fun hitsSortedByScoreDescending() {
        val result = QueryScorer.score(
            queryTerms = listOf("x"),
            docs = listOf(
                doc("one", "x", "无关"),
                doc("two", "x x", "x"),
            ),
            fieldWeights = mapOf("title" to 0.3, "body" to 0.2),
            phrase = null,
        )
        assertEquals(listOf("two", "one"), result.hits.map { it.docId })
    }

    /** 边界：同一词在多字段命中，matchedTerms 只记一次。 */
    @Test
    fun matchedTermsDeduplicated() {
        val result = QueryScorer.score(
            queryTerms = listOf("词"),
            docs = listOf(doc("a", "词", "词")),
            fieldWeights = mapOf("title" to 1.0, "body" to 1.0),
            phrase = null,
        )
        assertEquals(1, result.hits[0].matchedTerms.size)
    }

    /** 正常：统计累加查询、命中、空结果与非法计数及平均得分。 */
    @Test
    fun recorderAggregatesSearchFacts() {
        val recorder = Search2StatsRecorder()
        val good = QueryScorer.score(
            listOf("kotlin"), listOf(doc("a", "kotlin", "java")), mapOf("title" to 1.0), null,
        )
        recorder.record(good)
        val empty = QueryScorer.score(
            listOf("火星"), listOf(doc("b", "kotlin", "java")), mapOf("title" to 1.0), null,
        )
        recorder.record(empty)
        val bad = QueryScorer.score(
            listOf(" "), listOf(doc("c", "kotlin", "java")), mapOf("title" to 1.0), null,
        )
        recorder.record(bad)

        val stats = recorder.snapshot()
        assertEquals(3, stats.queryCount)
        assertEquals(1, stats.hitDocCount)
        assertEquals(1, stats.emptyResultCount)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.avgScore > 0.0)
    }

    /** 边界：无记录累加器快照归零，与 EMPTY 基线一致。 */
    @Test
    fun emptyRecorderMatchesEmptyBaseline() {
        val stats = Search2StatsRecorder().snapshot()
        assertEquals(Search2Stats.EMPTY, stats)
        assertEquals(0.0, stats.avgScore, 1e-9)
    }

    /** 边界：短语为空白时加成归零，不产生命中摘要。 */
    @Test
    fun blankPhraseHasZeroBonus() {
        val digest = PhraseMatcher.digest(listOf("kotlin 指南"), null)
        assertFalse(digest.found)
        assertEquals(0.0, digest.bonus, 1e-9)
    }
}
