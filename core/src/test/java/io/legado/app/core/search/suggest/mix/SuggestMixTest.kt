package io.legado.app.core.search.suggest.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多源合并 / 条数分档 / 留痕单测（纯 JVM，只用 org.junit，不引平台 / ui / 时钟类型）。
 *
 * 覆盖：同文本取高分、同分保留先到、输出分数降序字典序升序、取前 N、去重计数、limit 0 空表、
 * 三档条数（短 / 中 / 长）、负长度归 0、上限保护夹回、分来源贡献计数、去重与兜底标记、
 * 空轨迹零值；每条断言落到具体条目 / 分数 / 计数。
 */
class SuggestMixTest {

    private fun item(source: SuggestSource, text: String, score: Int) =
        SuggestItem(source, text, score)

    @Test
    fun mix_dedupeKeepsHigherScore() {
        val result = SuggestMix.mix(
            listOf(
                item(SuggestSource.HISTORY, "周南", 5),
                item(SuggestSource.HOT, "周南", 9),
            ),
            limit = 5,
        )
        assertEquals(1, result.items.size)
        assertEquals(9, result.items.first().score)
        assertEquals(SuggestSource.HOT, result.items.first().source)
        assertEquals(1, result.deduped)
    }

    @Test
    fun mix_tieScoreKeepsFirstArrival() {
        val result = SuggestMix.mix(
            listOf(
                item(SuggestSource.HISTORY, "周南", 5),
                item(SuggestSource.PREFIX, "周南", 5),
            ),
            limit = 5,
        )
        assertEquals(SuggestSource.HISTORY, result.items.first().source)
        assertEquals(1, result.deduped)
    }

    @Test
    fun mix_outputOrderScoreDescThenLexicographic() {
        val result = SuggestMix.mix(
            listOf(
                item(SuggestSource.HISTORY, "b", 5),
                item(SuggestSource.PREFIX, "a", 5),
                item(SuggestSource.HOT, "c", 9),
            ),
            limit = 5,
        )
        assertEquals(listOf("c", "a", "b"), result.items.map { it.text })
    }

    @Test
    fun mix_takeTopN() {
        val result = SuggestMix.mix(
            listOf(
                item(SuggestSource.HISTORY, "a", 1),
                item(SuggestSource.PREFIX, "b", 2),
                item(SuggestSource.HOT, "c", 3),
            ),
            limit = 2,
        )
        assertEquals(2, result.items.size)
        assertEquals(listOf("c", "b"), result.items.map { it.text })
    }

    @Test
    fun mix_dedupedCountTraced() {
        val result = SuggestMix.mix(
            listOf(
                item(SuggestSource.HISTORY, "a", 1),
                item(SuggestSource.HOT, "a", 2),
                item(SuggestSource.PREFIX, "a", 3),
            ),
            limit = 5,
        )
        assertEquals(1, result.items.size)
        assertEquals(2, result.deduped)
    }

    @Test
    fun mix_limitZeroReturnsEmpty() {
        val result = SuggestMix.mix(listOf(item(SuggestSource.HISTORY, "a", 5)), limit = 0)
        assertEquals(0, result.items.size)
        assertEquals(0, result.deduped)
    }

    @Test
    fun budget_shortTierThree() {
        assertEquals(3, SuggestBudget.budget(0))
        assertEquals(3, SuggestBudget.budget(1))
        assertEquals(3, SuggestBudget.budget(2))
    }

    @Test
    fun budget_midTierFive() {
        assertEquals(5, SuggestBudget.budget(3))
        assertEquals(5, SuggestBudget.budget(5))
    }

    @Test
    fun budget_longTierEight() {
        assertEquals(8, SuggestBudget.budget(6))
        assertEquals(8, SuggestBudget.budget(10))
    }

    @Test
    fun budget_negativeLengthTreatedAsZero() {
        assertEquals(3, SuggestBudget.budget(-4))
    }

    @Test
    fun clamp_upperAndLowerProtected() {
        assertEquals(SuggestBudget.MAX, SuggestBudget.clamp(100))
        assertEquals(0, SuggestBudget.clamp(-3))
        assertEquals(5, SuggestBudget.clamp(5))
    }

    @Test
    fun trace_recordsPerSourceContribution() {
        val trace = SuggestTrace.empty()
        trace.record(SuggestSource.HISTORY, 3)
        trace.record(SuggestSource.PREFIX, 2)
        trace.record(SuggestSource.HOT, 1)
        assertEquals(3, trace.contributionOf(SuggestSource.HISTORY))
        assertEquals(2, trace.contributionOf(SuggestSource.PREFIX))
        assertEquals(1, trace.contributionOf(SuggestSource.HOT))
        val snapshot = trace.snapshot()
        assertEquals(3, snapshot.contributions[SuggestSource.HISTORY])
    }

    @Test
    fun trace_marksDedupedAndFallback() {
        val trace = SuggestTrace.empty()
        trace.markDeduped(2)
        trace.markFallback()
        val snapshot = trace.snapshot()
        assertEquals(2, snapshot.deduped)
        assertEquals(true, snapshot.fallback)
    }

    @Test
    fun trace_emptySnapshotZeroes() {
        val snapshot = SuggestTrace.empty().snapshot()
        assertEquals(0, snapshot.deduped)
        assertEquals(false, snapshot.fallback)
        assertTrue(snapshot.contributions.values.all { it == 0 })
    }
}
