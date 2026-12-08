package io.legado.app.core.search.suggest.prefix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 前缀归一 / 前缀树 / 排序裁剪 / 兜底单测（纯 JVM，只用 org.junit，不引平台 / ui / 时钟类型）。
 *
 * 覆盖：去空白折叠、长度截断、上限 0、重复入库幂等、空白拒插留痕、超容量拒插留痕、前缀命中、
 * 取前 N 次数优先同分字典序、limit 0 空表、兜底两条非空、兜底去重去空白、不足两条给现有、
 * 历史次数挂接；每条断言落到具体词面 / 次数 / 计数。
 */
class SuggestPrefixTest {

    @Test
    fun normalize_trimsAndCollapsesInternalSpace() {
        assertEquals("周 南", PrefixKey.normalize("  周　南 "))
        assertEquals("", PrefixKey.normalize("   "))
    }

    @Test
    fun normalize_truncatesToMaxLen() {
        assertEquals("abc", PrefixKey.normalize("abcdef", maxLen = 3))
        assertEquals("abcde", PrefixKey.normalize("abcde", maxLen = 32))
    }

    @Test
    fun normalize_maxLenZeroReturnsEmpty() {
        assertEquals("", PrefixKey.normalize("abc", maxLen = 0))
        assertEquals("", PrefixKey.normalize("abc", maxLen = -1))
    }

    @Test
    fun insert_duplicateIsIdempotent() {
        val tree = PrefixTree()
        assertEquals(true, tree.insert("周南"))
        assertEquals(true, tree.insert("周南"))
        assertEquals(1, tree.size)
    }

    @Test
    fun insert_blankRejectedAndTraced() {
        val tree = PrefixTree()
        assertEquals(false, tree.insert("   "))
        assertEquals(1, tree.rejectedCount)
        assertEquals(0, tree.size)
    }

    @Test
    fun insert_overCapacityRejectedAndTraced() {
        val tree = PrefixTree(maxNodes = 2)
        assertEquals(true, tree.insert("a"))
        assertEquals(false, tree.insert("b"))
        assertEquals(1, tree.rejectedCount)
        assertEquals(2, tree.nodeCount)
        assertEquals(1, tree.size)
    }

    @Test
    fun startsWith_returnsHitsInDictionaryOrder() {
        val tree = PrefixTree()
        tree.insert("周颂")
        tree.insert("周南")
        tree.insert("关雎")
        assertEquals(listOf("周南", "周颂"), tree.startsWith("周"))
        assertEquals(0, tree.startsWith("庄").size)
    }

    @Test
    fun rank_takeTopNByHitsThenLexicographic() {
        val hits = listOf(
            PrefixRank.WordHit("b", 5),
            PrefixRank.WordHit("a", 5),
            PrefixRank.WordHit("c", 9),
        )
        val top = PrefixRank.rank(hits, limit = 2)
        assertEquals(listOf("c", "a"), top.map { it.text })
    }

    @Test
    fun rank_limitZeroReturnsEmpty() {
        val hits = listOf(PrefixRank.WordHit("a", 3))
        assertEquals(0, PrefixRank.rank(hits, limit = 0).size)
        assertEquals(0, PrefixRank.rank(hits, limit = -2).size)
    }

    @Test
    fun fallback_twoHotWordsNonEmpty() {
        val out = PrefixEmpty.fallback(listOf("诗经", "楚辞"))
        assertEquals(listOf("诗经", "楚辞"), out)
        assertEquals(2, out.size)
    }

    @Test
    fun fallback_dedupesAndTrims() {
        val out = PrefixEmpty.fallback(listOf("  诗经 ", "诗经", "楚辞"))
        assertEquals(listOf("诗经", "楚辞"), out)
    }

    @Test
    fun fallback_fewerThanTwoReturnsAvailable() {
        assertEquals(listOf("a"), PrefixEmpty.fallback(listOf("a")))
        assertEquals(0, PrefixEmpty.fallback(listOf("   ", "")).size)
    }

    @Test
    fun suggest_attachesHistoryHits() {
        val tree = PrefixTree()
        tree.insert("周南")
        tree.insert("周颂")
        val out = PrefixRank.suggest(tree, "周", history = mapOf("周南" to 4), limit = 5)
        assertEquals(listOf("周南", "周颂"), out.map { it.text })
        assertEquals(4, out.first { it.text == "周南" }.hits)
        assertEquals(0, out.first { it.text == "周颂" }.hits)
    }
}
