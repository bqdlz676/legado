package io.legado.app.core.host.colorfastweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：覆盖正常排序、TopK 截断、贡献分解、两套方案切换、
 * 非法入参跳过、幂等、空态与平局兜底；断言均为具体值。
 */
class ColorfastweightHostTest {

    private fun host() = ColorfastweightHost()

    private fun sample() = listOf(
        BloomCandidate("a", "金盏", 90.0, 20.0),
        BloomCandidate("b", "素馨", 70.0, 5.0),
        BloomCandidate("c", "垂丝", 50.0, 40.0),
        BloomCandidate("d", "玉玲珑", 80.0, 10.0)
    )

    @Test
    fun `空候选报告为空表且计数为零`() {
        val report = host().rank(emptyList(), WeightScheme.BALANCED, 3)
        assertTrue(report.entries.isEmpty())
        assertEquals(0, report.evaluated)
        assertEquals(0, report.skipped)
        assertEquals("", report.topId)
    }

    @Test
    fun `K 为零返空表`() {
        val report = host().rank(sample(), WeightScheme.BALANCED, 0)
        assertTrue(report.entries.isEmpty())
    }

    @Test
    fun `K 超过候选数取全部`() {
        val report = host().rank(sample(), WeightScheme.BALANCED, 99)
        assertEquals(4, report.entries.size)
    }

    @Test
    fun `均衡方案素馨居首`() {
        val report = host().rank(sample(), WeightScheme.BALANCED, 4)
        assertEquals("b", report.entries.first().candidate.id)
        assertEquals("c", report.entries.last().candidate.id)
    }

    @Test
    fun `逐条贡献占比之和为一`() {
        val report = host().rank(sample(), WeightScheme.BALANCED, 4)
        report.entries.forEach {
            assertEquals(1.0, it.fidelityShare + it.economyShare, 1e-9)
        }
    }

    @Test
    fun `贡献占比落在零到一之间`() {
        val report = host().rank(sample(), WeightScheme.ECONOMY_FIRST, 4)
        report.entries.forEach {
            assertTrue(it.fidelityShare in 0.0..1.0)
            assertTrue(it.economyShare in 0.0..1.0)
        }
    }

    @Test
    fun `仿真度 NaN 候选被跳过并计数`() {
        val input = sample() + BloomCandidate("e", "残朵", Double.NaN, 10.0)
        val report = host().rank(input, WeightScheme.BALANCED, 10)
        assertEquals(4, report.evaluated)
        assertEquals(1, report.skipped)
        assertTrue(report.entries.none { it.candidate.id == "e" })
    }

    @Test
    fun `负耗绸候选被跳过`() {
        val input = sample() + BloomCandidate("f", "错样", 80.0, -6.0)
        val report = host().rank(input, WeightScheme.ECONOMY_FIRST, 10)
        assertEquals(4, report.evaluated)
        assertEquals(1, report.skipped)
    }

    @Test
    fun `TopK 截断到请求条数`() {
        val report = host().rank(sample(), WeightScheme.BALANCED, 2)
        assertEquals(2, report.entries.size)
        assertEquals(1, report.entries.first().rank)
        assertEquals(2, report.entries.last().rank)
    }

    @Test
    fun `平局按编号升序兜底`() {
        val tied = listOf(
            BloomCandidate("b", "乙", 50.0, 20.0),
            BloomCandidate("a", "甲", 50.0, 20.0)
        )
        val report = host().rank(tied, WeightScheme.BALANCED, 2)
        assertEquals("a", report.entries.first().candidate.id)
        assertEquals("b", report.entries.last().candidate.id)
    }

    @Test
    fun `两次排序结果一致幂等`() {
        val h = host()
        assertEquals(h.rank(sample(), WeightScheme.ECONOMY_FIRST, 3),
            h.rank(sample(), WeightScheme.ECONOMY_FIRST, 3))
    }

    @Test
    fun `全零耗绸不触发除零省绸分归一`() {
        val zero = listOf(
            BloomCandidate("x", "甲", 60.0, 0.0),
            BloomCandidate("y", "乙", 80.0, 0.0)
        )
        val report = host().rank(zero, WeightScheme.BALANCED, 2)
        assertEquals(2, report.evaluated)
        assertTrue(report.entries.all { it.economyShare in 0.0..1.0 })
    }

    @Test
    fun `空报告统计各均值为零`() {
        val empty = host().rank(emptyList(), WeightScheme.BALANCED, 3)
        val stats = ColorfastweightStats().summarize(empty)
        assertEquals(0, stats.entryCount)
        assertEquals(0.0, stats.avgScore, 0.0)
        assertEquals(0.0, stats.bestScore, 0.0)
        assertEquals(0.0, stats.worstScore, 0.0)
    }

    @Test
    fun `统计均值最值取自有效条目`() {
        val report = host().rank(sample(), WeightScheme.BALANCED, 4)
        val stats = ColorfastweightStats().summarize(report)
        assertEquals(4, stats.entryCount)
        assertTrue(stats.bestScore >= stats.avgScore)
        assertTrue(stats.worstScore <= stats.avgScore)
    }

    @Test
    fun `两方案榜首相同记为未换位`() {
        val (balanced, economy) = host().compareSchemeTop(sample())
        val drift = ColorfastweightStats().drift(balanced, economy)
        assertFalse(drift.topSwitched)
    }

    @Test
    fun `方案权重和恒为一`() {
        assertEquals(1.0, WeightScheme.BALANCED.weightSum(), 1e-9)
        assertEquals(1.0, WeightScheme.ECONOMY_FIRST.weightSum(), 1e-9)
    }

    @Test
    fun `编号空串候选仍可入列不抛异常`() {
        val input = listOf(BloomCandidate("", "无名", 70.0, 10.0))
        val report = host().rank(input, WeightScheme.BALANCED, 1)
        assertEquals(1, report.evaluated)
        assertFalse(host().hasValidId(input.first()))
    }
}
