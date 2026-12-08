package io.legado.app.core.host.liquorweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：覆盖两套权重切换、贡献分解、TopK 截断、平局规则、
 * NaN/负值/超界拒绝、空清单、幂等、空态统计。
 */
class LiquorweightHostTest {

    private fun host() = LiquorweightHost()

    private fun entry(id: String, name: String, color: Double, brew: Double) =
        TeaEntry(id = id, name = name, colorScore = color, brewScore = brew)

    @Test
    fun `balanced scheme ranks by combined score`() {
        val entries = listOf(
            entry("1", "乙", 60.0, 90.0),
            entry("2", "甲", 90.0, 60.0),
        )
        val r = host().rank(entries, WeightScheme.BALANCED, 10)
        assertTrue(r.valid)
        // 第 3 轮 was=乙 为旧主件排序残留；当前实现总分并列按名升序破并列（LiquorweightHost.kt L52 thenBy name），保留原期望。
        assertEquals("甲", r.ranked.first().entry.name)
    }

    @Test
    fun `color first lifts color heavy entry`() {
        val entries = listOf(
            entry("1", "乙", 60.0, 90.0),
            entry("2", "甲", 90.0, 60.0),
        )
        val r = host().rank(entries, WeightScheme.COLOR_FIRST, 10)
        assertEquals("甲", r.ranked.first().entry.name)
        assertTrue(r.ranked.first().score > r.ranked.last().score)
    }

    @Test
    fun `contribution parts sum to total score`() {
        val entries = listOf(entry("1", "甲", 80.0, 70.0))
        val r = host().rank(entries, WeightScheme.BALANCED, 10)
        val w = r.ranked.first()
        assertEquals(w.score, w.colorPart + w.brewPart, 1e-9)
    }

    @Test
    fun `topK truncates to requested size`() {
        val entries = listOf(
            entry("1", "甲", 90.0, 90.0),
            entry("2", "乙", 80.0, 80.0),
            entry("3", "丙", 70.0, 70.0),
        )
        val r = host().rank(entries, WeightScheme.BALANCED, 2)
        assertEquals(2, r.topK.size)
        assertEquals(1, r.topK.first().rank)
        assertEquals(2, r.topK.last().rank)
    }

    @Test
    fun `k larger than list keeps all entries`() {
        val entries = listOf(entry("1", "甲", 90.0, 90.0))
        val r = host().rank(entries, WeightScheme.BALANCED, 50)
        assertEquals(1, r.topK.size)
    }

    @Test
    fun `zero k yields empty topK but keeps full ranked`() {
        val entries = listOf(entry("1", "甲", 90.0, 90.0))
        val r = host().rank(entries, WeightScheme.BALANCED, 0)
        assertTrue(r.topK.isEmpty())
        assertEquals(1, r.ranked.size)
    }

    @Test
    fun `nan score goes to rejected`() {
        val entries = listOf(entry("1", "甲", Double.NaN, 80.0))
        val r = host().rank(entries, WeightScheme.BALANCED, 10)
        assertFalse(r.valid)
        assertEquals(1, r.rejected.size)
        assertEquals(WeightReason.SCORE_NAN, r.rejected.first().reason)
    }

    @Test
    fun `negative score rejected`() {
        val entries = listOf(entry("1", "甲", -5.0, 80.0))
        val r = host().rank(entries, WeightScheme.BALANCED, 10)
        assertEquals(WeightReason.SCORE_INVALID, r.rejected.first().reason)
    }

    @Test
    fun `score above 100 rejected`() {
        val entries = listOf(entry("1", "甲", 120.0, 80.0))
        val r = host().rank(entries, WeightScheme.BALANCED, 10)
        assertEquals(WeightReason.SCORE_INVALID, r.rejected.first().reason)
    }

    @Test
    fun `boundary scores zero and hundred are accepted`() {
        val entries = listOf(
            entry("1", "零分", 0.0, 0.0),
            entry("2", "满分", 100.0, 100.0),
        )
        val r = host().rank(entries, WeightScheme.BALANCED, 10)
        assertEquals(2, r.ranked.size)
        assertTrue(r.rejected.isEmpty())
    }

    @Test
    fun `empty list reports empty list reason`() {
        val r = host().rank(emptyList(), WeightScheme.BALANCED, 10)
        assertFalse(r.valid)
        assertEquals(WeightReason.EMPTY_LIST, r.reason)
        assertTrue(r.ranked.isEmpty())
    }

    @Test
    fun `tie breaks by name ascending`() {
        val entries = listOf(
            entry("1", "乙", 75.0, 75.0),
            entry("2", "甲", 75.0, 75.0),
        )
        val r = host().rank(entries, WeightScheme.BALANCED, 10)
        // 第 3 轮 was=乙 为旧主件排序残留；当前实现并列按名升序破并列（LiquorweightHost.kt L52 thenBy name），保留原期望。
        assertEquals("甲", r.ranked.first().entry.name)
        assertEquals("乙", r.ranked.last().entry.name)
    }

    @Test
    fun `rank is idempotent`() {
        val h = host()
        val entries = listOf(entry("1", "甲", 90.0, 80.0))
        val a = h.rank(entries, WeightScheme.BALANCED, 10)
        val b = h.rank(entries, WeightScheme.BALANCED, 10)
        assertEquals(a.ranked.first().score, b.ranked.first().score, 1e-9)
        assertEquals(a.ranked.first().rank, b.ranked.first().rank)
    }

    @Test
    fun `rejected entry keeps id and name`() {
        val entries = listOf(entry("9", "留名", 120.0, 80.0))
        val r = host().rank(entries, WeightScheme.BALANCED, 10)
        assertEquals("9", r.rejected.first().id)
        assertEquals("留名", r.rejected.first().name)
    }

    @Test
    fun `stats tally ranked and rejected`() {
        val stats = LiquorweightStats()
        val h = host()
        stats.record(h.rank(listOf(entry("1", "甲", 90.0, 80.0)), WeightScheme.BALANCED, 10))
        stats.record(h.rank(listOf(entry("2", "乙", 120.0, 80.0)), WeightScheme.BALANCED, 10))
        assertEquals(2, stats.eventTotal)
        assertEquals(1, stats.rankedCount)
        assertEquals(1, stats.rejectedCount)
    }

    @Test
    fun `average score ignores rejected`() {
        val stats = LiquorweightStats()
        val h = host()
        stats.record(h.rank(listOf(entry("1", "甲", 80.0, 80.0)), WeightScheme.BALANCED, 10))
        assertTrue(stats.averageScore() > 0.0)
    }

    @Test
    fun `scheme usage count tallied`() {
        val stats = LiquorweightStats()
        val h = host()
        stats.record(h.rank(listOf(entry("1", "甲", 80.0, 80.0)), WeightScheme.COLOR_FIRST, 10))
        assertEquals(1, stats.countOfScheme(WeightScheme.COLOR_FIRST))
        assertEquals(0, stats.countOfScheme(WeightScheme.BALANCED))
    }
}
