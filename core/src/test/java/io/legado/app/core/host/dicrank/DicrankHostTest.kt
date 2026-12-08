package io.legado.app.core.host.dicrank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 候选排序单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DicrankHostTest {

    private fun host() = DicrankHost()

    private fun item(word: String, pos: PosTag, freq: Int, literal: Boolean) =
        RankItem(word = word, pos = pos, frequency = freq, isLiteral = literal)

    @Test
    fun `noun literal tops the list`() {
        val h = host()
        val items = listOf(
            item("动词", PosTag.Verb, 90, false),
            item("名词", PosTag.Noun, 100, true),
        )
        val state = h.rank(items, 10)
        val ready = state as DicrankState.Ready
        assertEquals("名词", ready.ranked.first().word)
    }

    @Test
    fun `literal adjective beats non literal verb`() {
        val h = host()
        val items = listOf(
            item("动词", PosTag.Verb, 90, false),
            item("形词", PosTag.Adjective, 50, true),
        )
        val state = h.rank(items, 10)
        val ready = state as DicrankState.Ready
        assertEquals(listOf("形词", "动词"), ready.ranked.map { it.word })
    }

    @Test
    fun `score composes pos freq and literal bonus`() {
        val h = host()
        val state = h.rank(listOf(item("名词", PosTag.Noun, 100, true)), 10)
        val ready = state as DicrankState.Ready
        assertEquals(65, ready.ranked.single().score)
    }

    @Test
    fun `freq points capped at ten`() {
        val h = host()
        val state = h.rank(listOf(item("名词", PosTag.Noun, 150, false)), 10)
        val ready = state as DicrankState.Ready
        assertEquals(50, ready.ranked.single().score)
    }

    @Test
    fun `same score higher frequency ranks ahead`() {
        val h = host()
        val items = listOf(
            item("弱", PosTag.Other, 3, false),
            item("强", PosTag.Other, 9, false),
        )
        val state = h.rank(items, 10)
        val ready = state as DicrankState.Ready
        assertEquals(listOf("强", "弱"), ready.ranked.map { it.word })
    }

    @Test
    fun `same score and frequency tie broken by word ascending`() {
        val h = host()
        val items = listOf(
            item("beta", PosTag.Other, 5, false),
            item("alpha", PosTag.Other, 5, false),
        )
        val state = h.rank(items, 10)
        val ready = state as DicrankState.Ready
        assertEquals(listOf("alpha", "beta"), ready.ranked.map { it.word })
    }

    @Test
    fun `limit truncation degrades and counts dropped`() {
        val h = host()
        val items = listOf(
            item("甲", PosTag.Noun, 100, true),
            item("乙", PosTag.Verb, 80, false),
            item("丙", PosTag.Adjective, 60, true),
        )
        val state = h.rank(items, 2)
        val degraded = state as DicrankState.Degraded
        assertEquals(2, degraded.ranked.size)
        assertEquals(1, degraded.dropped)
    }

    @Test
    fun `limit below one clamped to one`() {
        val h = host()
        val items = listOf(
            item("甲", PosTag.Noun, 100, true),
            item("乙", PosTag.Verb, 80, false),
        )
        val state = h.rank(items, 0)
        val degraded = state as DicrankState.Degraded
        assertEquals(1, degraded.ranked.size)
        assertEquals(1, degraded.dropped)
    }

    @Test
    fun `empty submission yields empty state`() {
        val h = host()
        val state = h.rank(emptyList(), 10)
        assertTrue(state is DicrankState.Empty)
    }

    @Test
    fun `blank word entries are filtered out`() {
        val h = host()
        val items = listOf(
            item("  ", PosTag.Noun, 100, true),
            item("实词", PosTag.Verb, 10, false),
        )
        val state = h.rank(items, 10)
        val degraded = state as DicrankState.Degraded
        assertEquals(listOf("实词"), degraded.ranked.map { it.word })
        assertEquals(1, degraded.dropped)
    }

    @Test
    fun `stats accumulate submitted ranked and dropped`() {
        val h = host()
        val items = listOf(
            item("甲", PosTag.Noun, 100, true),
            item("乙", PosTag.Verb, 80, false),
            item("丙", PosTag.Adjective, 60, true),
        )
        h.rank(items, 2)
        val snap = h.stats().snapshot()
        assertEquals(3, snap.submitted)
        assertEquals(2, snap.ranked)
        assertEquals(1, snap.dropped)
    }

    @Test
    fun `stage mirrors ready state`() {
        val h = host()
        h.rank(listOf(item("实词", PosTag.Noun, 10, false)), 10)
        assertEquals(DicrankStage.Ready, h.stage())
    }

    @Test
    fun `stats merge sums every field`() {
        val a = DicrankStats.Empty.bumpSubmitted(3).bumpRanked(2).bumpDropped(1)
        val b = DicrankStats.Empty.bumpSubmitted(1).bumpRanked(1)
        val merged = a.merge(b)
        assertEquals(DicrankSnapshot(submitted = 4, ranked = 3, dropped = 1), merged.snapshot())
    }

    @Test
    fun `stage mirrors degraded and empty state`() {
        val h = host()
        h.rank(
            listOf(
                item("甲", PosTag.Noun, 100, true),
                item("乙", PosTag.Verb, 80, false),
            ),
            1,
        )
        assertEquals(DicrankStage.Degraded, h.stage())
        h.rank(emptyList(), 10)
        assertEquals(DicrankStage.Empty, h.stage())
    }

    @Test
    fun `negative frequency yields zero frequency points`() {
        val h = host()
        val state = h.rank(listOf(item("弱", PosTag.Other, -5, false)), 10)
        val ready = state as DicrankState.Ready
        assertEquals(10, ready.ranked.single().score)
    }

    @Test
    fun `stats bumps produce immutable counters`() {
        val s = DicrankStats.Empty.bumpSubmitted(4).bumpRanked(2).bumpDropped(2)
        assertEquals(DicrankSnapshot(submitted = 4, ranked = 2, dropped = 2), s.snapshot())
    }
}
