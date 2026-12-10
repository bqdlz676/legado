package io.legado.app.core.search.suggest.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 历史归并 / 排序 / 淘汰单测（纯 JVM，只用 org.junit，不引平台 / ui / 时钟类型）。
 *
 * 覆盖：去空白折叠、大小写归并保留首见写法、次数累加、时刻取晚、空白剔除、三层全序排序、
 * 同刻字典序 tie-break、排序可复现、容量淘汰最久未用、同刻淘汰字典序、淘汰确定性、容量 0、
 * 未超容量直通；每条断言落到具体条目字段 / 顺序 / 淘汰集合。
 */
class SuggestHistoryTest {

    private fun entry(keyword: String, hits: Int, at: Long) = HistoryEntry(keyword, hits, at)

    @Test
    fun normalize_trimsWhitespaceAndFoldsInternalSpace() {
        assertEquals("西 窗 记", HistoryMerge.normalize("  西  窗　记 "))
        assertEquals("", HistoryMerge.normalize("   "))
    }

    @Test
    fun normalize_isCaseInsensitive() {
        assertTrue(HistoryMerge.sameKey("Book", "BOOK"))
        assertTrue(HistoryMerge.sameKey("  book ", "Book"))
        assertFalse(HistoryMerge.sameKey("book", "look"))
    }

    @Test
    fun merge_accumulatesHits() {
        val merged = HistoryMerge.merge(entry("Book", 2, 100L), entry("book", 3, 200L))
        assertEquals(5, merged.hits)
    }

    @Test
    fun merge_takesLaterTimestamp() {
        val later = HistoryMerge.merge(entry("Book", 1, 100L), entry("book", 1, 300L))
        assertEquals(300L, later.lastUsedAtMs)
        val earlierWinsNot = HistoryMerge.merge(entry("Book", 1, 300L), entry("book", 1, 100L))
        assertEquals(300L, earlierWinsNot.lastUsedAtMs)
    }

    @Test
    fun merge_keepsFirstSeenWriting() {
        val merged = HistoryMerge.merge(entry("Book", 1, 100L), entry("BOOK", 1, 200L))
        assertEquals("Book", merged.keyword)
    }

    @Test
    fun consolidate_groupsCaseAndSpaceVariants() {
        val list = listOf(
            entry("Book", 1, 100L),
            entry("  book  ", 2, 200L),
            entry("BOOK", 3, 150L),
        )
        val merged = HistoryMerge.consolidate(list)
        assertEquals(1, merged.size)
        assertEquals("Book", merged.first().keyword)
        assertEquals(6, merged.first().hits)
        assertEquals(200L, merged.first().lastUsedAtMs)
    }

    @Test
    fun consolidate_skipsBlankEntries() {
        val merged = HistoryMerge.consolidate(listOf(entry("   ", 2, 100L), entry("", 1, 50L)))
        assertEquals(0, merged.size)
    }

    @Test
    fun rank_ordersByHitsDesc() {
        val ranked = HistoryRank.rank(
            listOf(entry("a", 1, 10L), entry("b", 3, 10L), entry("c", 2, 10L)),
        )
        assertEquals(listOf("b", "c", "a"), ranked.map { it.keyword })
    }

    @Test
    fun rank_tieHitsBreaksByTimestampDesc() {
        val ranked = HistoryRank.rank(
            listOf(entry("a", 2, 10L), entry("b", 2, 30L), entry("c", 2, 20L)),
        )
        assertEquals(listOf("b", "c", "a"), ranked.map { it.keyword })
    }

    @Test
    fun rank_tieHitsAndTimeBreaksByDictionaryAsc() {
        val ranked = HistoryRank.rank(
            listOf(entry("b", 2, 10L), entry("a", 2, 10L), entry("c", 2, 10L)),
        )
        assertEquals(listOf("a", "b", "c"), ranked.map { it.keyword })
    }

    @Test
    fun rank_totalOrderReproducible() {
        val input = listOf(
            entry("b", 2, 10L), entry("a", 3, 10L), entry("c", 2, 20L),
            entry("a", 2, 10L), entry("d", 1, 30L),
        )
        assertEquals(HistoryRank.rank(input), HistoryRank.rank(input.reversed()))
    }

    @Test
    fun trim_evictsLeastRecentlyUsed() {
        val result = HistoryTrim.trim(
            listOf(entry("a", 1, 100L), entry("b", 1, 300L), entry("c", 1, 200L)),
            capacity = 2,
        )
        assertEquals(listOf("b", "c"), result.kept.map { it.keyword })
        assertEquals(listOf("a"), result.evicted.map { it.keyword })
    }

    @Test
    fun trim_sameTimestampEvictsDictionaryFirst() {
        val result = HistoryTrim.trim(
            listOf(entry("b", 1, 100L), entry("a", 1, 100L)),
            capacity = 1,
        )
        assertEquals(listOf("b"), result.kept.map { it.keyword })
        assertEquals(listOf("a"), result.evicted.map { it.keyword })
    }

    @Test
    fun trim_deterministicAcrossRuns() {
        val input = listOf(
            entry("a", 1, 100L), entry("b", 1, 100L), entry("c", 1, 200L), entry("d", 1, 50L),
        )
        val first = HistoryTrim.trim(input, 2)
        val second = HistoryTrim.trim(input.reversed(), 2)
        assertEquals(first.kept, second.kept)
        assertEquals(first.evicted, second.evicted)
    }

    @Test
    fun trim_capacityZeroKeepsNone() {
        val result = HistoryTrim.trim(listOf(entry("a", 1, 100L), entry("b", 1, 200L)), capacity = 0)
        assertEquals(0, result.kept.size)
        assertEquals(2, result.evicted.size)
    }

    @Test
    fun trim_withinCapacityPassesThrough() {
        val result = HistoryTrim.trim(listOf(entry("a", 1, 100L)), capacity = 5)
        assertEquals(1, result.kept.size)
        assertEquals(0, result.evicted.size)
    }
}
