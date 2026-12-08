package io.legado.app.core.host.dictlookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 词典查词与历史单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DictLookupTest {

    private fun host(capacity: Int = 20) = DictLookupHost(capacity)

    private fun hit(word: String, dict: String, score: Int) =
        LookupHit(word = word, fromDict = dict, score = score)

    private fun entry(word: String, dictId: String, brief: String, ms: Long) =
        LookupEntry(word = word, dictId = dictId, brief = brief, seenAtMs = ms)

    @Test
    fun `exact mode matches only equal word`() {
        val h = host()
        val pool = listOf(hit("apple", "d1", 80), hit("apply", "d2", 70))
        val result = h.lookup("apple", pool, LookupMode.Exact)
        assertEquals(listOf("apple"), result.map { it.word })
    }

    @Test
    fun `prefix mode matches words starting with query`() {
        val h = host()
        val pool = listOf(hit("apple", "d1", 80), hit("apply", "d2", 70), hit("banana", "d3", 60))
        val result = h.lookup("app", pool, LookupMode.Prefix)
        assertEquals(listOf("apple", "apply"), result.map { it.word })
    }

    @Test
    fun `fuzzy mode matches words containing query`() {
        val h = host()
        val pool = listOf(hit("apple", "d1", 80), hit("apply", "d2", 70))
        val result = h.lookup("ple", pool, LookupMode.Fuzzy)
        assertEquals(listOf("apple"), result.map { it.word })
    }

    @Test
    fun `results sorted score desc then word asc`() {
        val h = host()
        val pool = listOf(
            hit("carr", "d1", 90),
            hit("alpha", "d2", 90),
            hit("ban", "d3", 80),
        )
        val result = h.lookup("a", pool, LookupMode.Fuzzy)
        assertEquals(listOf("alpha", "carr", "ban"), result.map { it.word })
    }

    @Test
    fun `empty word returns empty list and no lookup counted`() {
        val h = host()
        val pool = listOf(hit("apple", "d1", 80))
        val result = h.lookup("", pool, LookupMode.Exact)
        assertTrue(result.isEmpty())
        assertEquals(0, h.stats().snapshot().lookups)
    }

    @Test
    fun `record duplicate word moves entry to front`() {
        val h = host()
        h.record(entry("alpha", "d1", "一", 100))
        h.record(entry("beta", "d1", "二", 200))
        h.record(entry("alpha", "d1", "一新", 300))
        assertEquals(listOf("alpha", "beta"), h.history().map { it.word })
        assertEquals("一新", h.history().first().brief)
    }

    @Test
    fun `overflow evicts oldest entry`() {
        val h = host(capacity = 2)
        h.record(entry("a", "d1", "", 100))
        h.record(entry("b", "d1", "", 200))
        h.record(entry("c", "d1", "", 300))
        assertEquals(listOf("c", "b"), h.history().map { it.word })
    }

    @Test
    fun `same word different case treated as duplicate`() {
        val h = host()
        h.record(entry("Apple", "d1", "旧", 100))
        h.record(entry("apple", "d1", "新", 200))
        assertEquals(1, h.history().size)
        assertEquals("新", h.history().single().brief)
    }

    @Test
    fun `history ordered newest to oldest`() {
        val h = host()
        h.record(entry("a", "d1", "", 100))
        h.record(entry("b", "d1", "", 200))
        h.record(entry("c", "d1", "", 300))
        assertEquals(listOf("c", "b", "a"), h.history().map { it.word })
    }

    @Test
    fun `clearHistory empties history`() {
        val h = host()
        h.record(entry("a", "d1", "", 100))
        h.clearHistory()
        assertTrue(h.history().isEmpty())
    }

    @Test
    fun `suggest limit below one clamped to one`() {
        val h = host()
        h.record(entry("apple", "d1", "", 100))
        h.record(entry("apricot", "d1", "", 200))
        assertEquals(1, h.suggest("ap", 0).size)
    }

    @Test
    fun `suggest limit above twenty clamped to twenty`() {
        val h = host(capacity = 30)
        repeat(25) { h.record(entry("z$it", "d1", "", 100L + it)) }
        assertEquals(20, h.suggest("z", 99).size)
    }

    @Test
    fun `suggest empty prefix returns empty list`() {
        val h = host()
        h.record(entry("apple", "d1", "", 100))
        assertTrue(h.suggest("", 10).isEmpty())
    }

    @Test
    fun `suggest returns matching history words in history order`() {
        val h = host()
        h.record(entry("banana", "d1", "", 100))
        h.record(entry("apple", "d1", "", 200))
        assertEquals(listOf("apple"), h.suggest("ap", 10))
    }

    @Test
    fun `hitRate zero lookups returns zero`() {
        assertEquals(0f, DictLookupStats.Empty.hitRate(), 1e-6f)
    }

    @Test
    fun `stats merge sums every field`() {
        val a = DictLookupStats.Empty.bumpHit().bumpHit()
        val b = DictLookupStats.Empty.bumpMiss()
        val merged = a.merge(b)
        assertEquals(DictStatsSnapshot(lookups = 3, hits = 2, misses = 1), merged.snapshot())
    }

    @Test
    fun `hitRate reflects hit over lookup ratio`() {
        val s = DictLookupStats.Empty.bumpHit().bumpHit().bumpMiss()
        assertEquals(2f / 3f, s.hitRate(), 1e-6f)
    }

    @Test
    fun `lookup miss increments miss count`() {
        val h = host()
        val pool = listOf(hit("apple", "d1", 80))
        h.lookup("zzz", pool, LookupMode.Exact)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.lookups)
        assertEquals(1, snap.misses)
        assertEquals(0, snap.hits)
    }

    @Test
    fun `lookup hit increments hit count`() {
        val h = host()
        val pool = listOf(hit("apple", "d1", 80))
        h.lookup("apple", pool, LookupMode.Exact)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.lookups)
        assertEquals(1, snap.hits)
    }

    @Test
    fun `clear history keeps accumulated stats`() {
        val h = host()
        h.lookup("apple", listOf(hit("apple", "d1", 80)), LookupMode.Exact)
        h.clearHistory()
        assertTrue(h.history().isEmpty())
        assertEquals(1, h.stats().snapshot().hits)
    }

    @Test
    fun `suggest matches prefix case insensitively`() {
        val h = host()
        h.record(entry("APPLE", "d1", "", 100))
        assertEquals(listOf("APPLE"), h.suggest("ap", 10))
    }

    @Test
    fun `bump lookup records one lookup with no hit miss`() {
        val s = DictLookupStats.Empty.bumpLookup()
        assertEquals(DictStatsSnapshot(lookups = 1, hits = 0, misses = 0), s.snapshot())
    }
}
