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

    @Test
    fun `compare scheme top pair and economy bias`() {
        val (balanced, economy) = host().compareSchemeTop(sample())
        assertEquals("b", balanced)
        assertEquals("b", economy)
        assertEquals(0.0, host().economyBias(WeightScheme.BALANCED), 1e-9)
        assertEquals(0.3, host().economyBias(WeightScheme.ECONOMY_FIRST), 1e-9)
    }

    @Test
    fun `avg fidelity consumption high fidelity most economical`() {
        assertEquals(72.5, host().avgFidelity(sample()), 1e-9)
        assertEquals(18.75, host().avgConsumption(sample()), 1e-9)
        assertEquals(2, host().highFidelity(sample()).size)
        assertEquals("b", host().mostEconomical(sample()))
        assertEquals("", host().mostEconomical(emptyList()))
    }

    @Test
    fun `validate reasons and scheme note table`() {
        val h = host()
        assertEquals(InvalidReason.NONE, h.validate(sample().first()).reason)
        assertEquals(InvalidReason.NAN_FIDELITY, h.validate(BloomCandidate("x", "", Double.NaN, 1.0)).reason)
        assertEquals(InvalidReason.NEG_FIDELITY, h.validate(BloomCandidate("x", "", -1.0, 1.0)).reason)
        assertEquals(InvalidReason.NAN_CONSUMPTION, h.validate(BloomCandidate("x", "", 10.0, Double.NaN)).reason)
        assertEquals(InvalidReason.NEG_CONSUMPTION, h.validate(BloomCandidate("x", "", 10.0, -1.0)).reason)
        assertTrue(h.schemeNote(WeightScheme.BALANCED).contains("均衡"))
        assertEquals(2, h.schemeTable().size)
    }

    @Test
    fun `rank default summary prefers economy ids name flags`() {
        val report = host().rankDefault(sample())
        assertEquals(WeightDefaults.DEFAULT_TOP_K.coerceAtMost(sample().size), report.entries.size)
        assertTrue(host().summary(sample().first()).contains("a"))
        assertFalse(host().prefersEconomy(WeightScheme.BALANCED))
        assertTrue(host().prefersEconomy(WeightScheme.ECONOMY_FIRST))
        assertEquals(listOf("a", "b", "c", "d"), host().idsOf(sample()))
        assertTrue(host().hasName(sample().first()))
    }

    @Test
    fun `stats spread leans band counts top n upper share thirds`() {
        val stats = ColorfastweightStats()
        val report = host().rank(sample(), WeightScheme.BALANCED, 4)
        val snap = stats.summarize(report)
        assertEquals(0.5375, stats.scoreSpread(snap), 1e-9)
        assertTrue(stats.leansEconomy(snap).not())
        val bands = stats.bandCounts(report.entries)
        assertEquals(2, bands[ScoreBand.UPPER])
        assertEquals(1, bands[ScoreBand.MIDDLE])
        assertEquals(1, bands[ScoreBand.LOWER])
        assertEquals((0.7875 + 0.775) / 2.0, stats.topNAvg(report.entries, 2), 1e-9)
        assertEquals(0.5, stats.upperShare(report.entries), 1e-9)
        assertEquals(listOf(1, 0, 3), stats.thirds(report.entries))
        assertEquals(5.0, stats.minConsumption(report.entries), 1e-9)
        assertEquals(ScoreBand.LOWER, stats.worstBand(snap))
        assertEquals(snap.avgEconomyShare - snap.avgFidelityShare, stats.shareBias(snap), 1e-9)
    }

    @Test
    fun `stats drift switched and report field passthrough`() {
        val stats = ColorfastweightStats()
        val drift = stats.drift("a", "b")
        assertTrue(drift.topSwitched)
        val report = host().rank(sample(), WeightScheme.BALANCED, 3)
        assertEquals(1, stats.schemeList(report).size)
        assertEquals(0, stats.skippedOf(report))
        assertEquals(4, stats.evaluatedOf(report))
        assertEquals(3, stats.requestedTopK(report))
    }
}
