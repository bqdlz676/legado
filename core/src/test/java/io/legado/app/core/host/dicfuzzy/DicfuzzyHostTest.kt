package io.legado.app.core.host.dicfuzzy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 模糊匹配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DicfuzzyHostTest {

    private fun host(threshold: Int = 2) = DicfuzzyHost(threshold)

    private fun entry(word: String, frequency: Int) = FuzzyEntry(word = word, frequency = frequency)

    @Test
    fun `exact match carries distance zero and ranks first`() {
        val h = host()
        val pool = listOf(entry("abc", 5), entry("abd", 3))
        val state = h.match("abc", pool)
        val ready = state as DicfuzzyState.Ready
        assertEquals("abc", ready.matches.first().word)
        assertEquals(0, ready.matches.first().distance)
    }

    @Test
    fun `lower distance ranks ahead`() {
        val h = host()
        val pool = listOf(entry("xyz", 1), entry("abd", 1), entry("abc", 1))
        val state = h.match("abc", pool)
        val degraded = state as DicfuzzyState.Degraded
        assertEquals(listOf("abc", "abd"), degraded.matches.map { it.word })
        assertEquals(1, degraded.rejected)
    }

    @Test
    fun `same distance shorter word ranks ahead`() {
        val h = host()
        val pool = listOf(entry("abd", 3), entry("ab", 4))
        val state = h.match("abc", pool)
        val ready = state as DicfuzzyState.Ready
        assertEquals(listOf("ab", "abd"), ready.matches.map { it.word })
    }

    @Test
    fun `same distance and length higher frequency ranks ahead`() {
        val h = host()
        val pool = listOf(entry("abd", 2), entry("abe", 9))
        val state = h.match("abc", pool)
        val ready = state as DicfuzzyState.Ready
        assertEquals(listOf("abe", "abd"), ready.matches.map { it.word })
    }

    @Test
    fun `over threshold entry is excluded`() {
        val h = host(2)
        val pool = listOf(entry("abc", 1), entry("xyz", 1))
        val state = h.match("abc", pool)
        val degraded = state as DicfuzzyState.Degraded
        assertEquals(listOf("abc"), degraded.matches.map { it.word })
        assertEquals(1, degraded.rejected)
    }

    @Test
    fun `threshold zero keeps exact only`() {
        val h = host(0)
        val pool = listOf(entry("abc", 1), entry("abd", 1))
        val state = h.match("abc", pool)
        val degraded = state as DicfuzzyState.Degraded
        assertEquals(listOf("abc"), degraded.matches.map { it.word })
        assertEquals(1, degraded.rejected)
    }

    @Test
    fun `blank query yields empty state`() {
        val h = host()
        val state = h.match("   ", listOf(entry("abc", 1)))
        assertTrue(state is DicfuzzyState.Empty)
    }

    @Test
    fun `empty pool yields empty state`() {
        val h = host()
        val state = h.match("abc", emptyList())
        assertTrue(state is DicfuzzyState.Empty)
    }

    @Test
    fun `all entries over threshold yields empty state`() {
        val h = host(1)
        val pool = listOf(entry("xyz", 1), entry("qrs", 1))
        val state = h.match("abc", pool)
        assertTrue(state is DicfuzzyState.Empty)
    }

    @Test
    fun `blank pool entry counts as rejected`() {
        val h = host()
        val pool = listOf(entry("abc", 1), entry("", 1))
        val state = h.match("abc", pool)
        val degraded = state as DicfuzzyState.Degraded
        assertEquals(1, degraded.rejected)
    }

    @Test
    fun `stats accumulate matched and rejected`() {
        val h = host(2)
        h.match("abc", listOf(entry("abc", 1), entry("xyz", 1)))
        val snap = h.stats().snapshot()
        assertEquals(1, snap.queries)
        assertEquals(1, snap.matched)
        assertEquals(1, snap.rejected)
    }

    @Test
    fun `tie resolved by word ascending as deterministic fallback`() {
        val h = host()
        val pool = listOf(entry("abe", 3), entry("abd", 3))
        val state = h.match("abc", pool)
        val ready = state as DicfuzzyState.Ready
        assertEquals(listOf("abd", "abe"), ready.matches.map { it.word })
    }

    @Test
    fun `stats merge sums every field`() {
        val a = DicfuzzyStats.Empty.bumpQuery().bumpMatched(2).bumpRejected(1)
        val b = DicfuzzyStats.Empty.bumpQuery().bumpRejected(3)
        val merged = a.merge(b)
        assertEquals(DicfuzzySnapshot(queries = 2, matched = 2, rejected = 4), merged.snapshot())
    }

    @Test
    fun `stage mirrors ready state`() {
        val h = host()
        h.match("abc", listOf(entry("abc", 1)))
        assertEquals(DicfuzzyStage.Ready, h.stage())
    }

    @Test
    fun `stage mirrors degraded and empty state`() {
        val h = host(2)
        h.match("abc", listOf(entry("abc", 1), entry("xyz", 1)))
        assertEquals(DicfuzzyStage.Degraded, h.stage())
        h.match("  ", emptyList())
        assertEquals(DicfuzzyStage.Empty, h.stage())
    }

    @Test
    fun `threshold outside range clamps to bounds`() {
        val wide = DicfuzzyHost(99)
        val wideState = wide.match("abc", listOf(entry("xyz", 1)))
        assertTrue(wideState is DicfuzzyState.Ready)
        val tight = DicfuzzyHost(-1)
        val tightState = tight.match("abc", listOf(entry("abc", 1), entry("abd", 1)))
        val degraded = tightState as DicfuzzyState.Degraded
        assertEquals(listOf("abc"), degraded.matches.map { it.word })
    }

    @Test
    fun `stats bumps produce immutable counters`() {
        val s = DicfuzzyStats.Empty.bumpQuery().bumpMatched(3).bumpRejected(2)
        assertEquals(DicfuzzySnapshot(1, 3, 2), s.snapshot())
    }
}
