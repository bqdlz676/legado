package io.legado.app.core.host.offeringweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序纯 JVM 单测：两段贡献分解、方案切换、TopK 截断逐条钉死。
 * 覆盖正常、边界（0/极大/NaN）、非法入参、幂等、空态、同分归属。
 */
class OfferingweightHostTest {

    private fun host() = OfferingweightHost()

    private fun rank(
        h: OfferingweightHost,
        entries: List<WeightEntry>,
        k: Int = 3,
        scheme: WeightScheme = WeightScheme.TEMPLE_FIRST,
    ) {
        h.dispatch(WeightEvent.Rank(entries = entries, k = k, scheme = scheme, nowMs = 0L))
    }

    private fun sample() = listOf(
        WeightEntry("A", 10, 4.0),
        WeightEntry("B", 5, 10.0),
        WeightEntry("C", 2, 2.0),
    )

    @Test
    fun `initial report empty`() {
        val h = host()
        assertTrue(h.report.topK.isEmpty())
        assertTrue(h.report.all.isEmpty())
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `temple first ranks alcove heavy first`() {
        val h = host()
        rank(h, sample(), scheme = WeightScheme.TEMPLE_FIRST)
        assertEquals(listOf("A", "B", "C"), h.report.all.map { it.id })
        assertEquals(1, h.report.all[0].rank)
        assertEquals(2, h.report.all[1].rank)
        assertEquals(3, h.report.all[2].rank)
    }

    @Test
    fun `contribution decomposition splits two segments`() {
        val h = host()
        rank(h, sample(), scheme = WeightScheme.TEMPLE_FIRST)
        val a = h.report.all.first { it.id == "A" }
        assertEquals(1.0, a.normAlcove, 1e-9)
        assertEquals(0.4, a.normOffering, 1e-9)
        assertEquals(0.6, a.alcoveContribution, 1e-9)
        assertEquals(0.16, a.offeringContribution, 1e-9)
        assertEquals(0.76, a.total, 1e-9)
    }

    @Test
    fun `offering first flips top two`() {
        val h = host()
        rank(h, sample(), scheme = WeightScheme.OFFERING_FIRST)
        assertEquals(listOf("B", "A", "C"), h.report.all.map { it.id })
        val b = h.report.all.first { it.id == "B" }
        assertEquals(0.2, b.alcoveContribution, 1e-9)
        assertEquals(0.6, b.offeringContribution, 1e-9)
        assertEquals(0.8, b.total, 1e-9)
    }

    @Test
    fun `top k truncates list`() {
        val h = host()
        rank(h, sample(), k = 2)
        assertEquals(2, h.report.topK.size)
        assertEquals(listOf("A", "B"), h.report.topK.map { it.id })
        assertEquals(2, h.stats.lastTopKSize)
    }

    @Test
    fun `zero k yields empty top k`() {
        val h = host()
        rank(h, sample(), k = 0)
        assertTrue(h.report.topK.isEmpty())
        assertEquals(3, h.report.all.size)
    }

    @Test
    fun `k larger than batch keeps all`() {
        val h = host()
        rank(h, sample(), k = 50)
        assertEquals(3, h.report.topK.size)
    }

    @Test
    fun `negative alcove entry is invalid with zero score`() {
        val h = host()
        rank(h, listOf(WeightEntry("X", -1, 4.0)))
        val row = h.report.all.first()
        assertFalse(row.valid)
        assertEquals(0, row.rank)
        assertEquals(0.0, row.alcoveContribution, 1e-9)
        assertEquals(0.0, row.total, 1e-9)
        assertEquals(1, h.report.invalidCount)
    }

    @Test
    fun `nan offering entry is invalid`() {
        val h = host()
        rank(h, listOf(WeightEntry("X", 3, Double.NaN)))
        assertFalse(h.report.all.first().valid)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative offering entry is invalid`() {
        val h = host()
        rank(h, listOf(WeightEntry("X", 3, -2.0)))
        assertFalse(h.report.all.first().valid)
    }

    // 边界值：龛位 0、祭品 0 恰为合法下沿，判定式 `alcoveCount < 0`/`offer < 0`（Host:187,191）均不命中；
    // 手算：两段最大值皆 0，归一回 0、总分为 0，条目仍判 VALID。
    @Test
    fun `龛位与祭品恰为零仍判合法`() {
        val h = host()
        rank(h, listOf(WeightEntry("Z", 0, 0.0)))
        val row = h.report.all.first()
        assertTrue(row.valid)
        assertEquals(InvalidReason.VALID, row.invalidReason)
    }

    // 边界值：祭品为正无穷，判定式 `offer.isInfinite()`（Host:190）先于大小比较，归 INF_OFFERING 非法。
    @Test
    fun `无穷祭品量归 INF 非法`() {
        val h = host()
        rank(h, listOf(WeightEntry("I", 3, Double.POSITIVE_INFINITY)))
        val row = h.report.all.first()
        assertFalse(row.valid)
        assertEquals(InvalidReason.INF_OFFERING, row.invalidReason)
    }

    @Test
    fun `invalid entries trail behind valid ones`() {
        val h = host()
        rank(h, listOf(WeightEntry("Bad", -1, 4.0), WeightEntry("Good", 5, 5.0)))
        assertEquals(listOf("Good", "Bad"), h.report.all.map { it.id })
        assertEquals(1, h.report.all[0].rank)
        assertEquals(0, h.report.all[1].rank)
    }

    @Test
    fun `empty batch lands empty stage`() {
        val h = host()
        rank(h, emptyList())
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(0, h.report.entryCount)
        assertEquals(0, h.report.invalidCount)
    }

    @Test
    fun `tie total breaks by id ascending`() {
        val h = host()
        rank(h, listOf(WeightEntry("E", 4, 0.0), WeightEntry("D", 4, 0.0)))
        assertEquals(listOf("D", "E"), h.report.all.map { it.id })
    }

    @Test
    fun `repeated rank is idempotent on report`() {
        val h = host()
        rank(h, sample())
        val first = h.report
        rank(h, sample())
        assertEquals(first, h.report)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.rankedCount)
    }

    @Test
    fun `reset clears report but keeps stats`() {
        val h = host()
        rank(h, sample())
        h.dispatch(WeightEvent.Reset)
        assertTrue(h.report.all.isEmpty())
        assertEquals(WeightStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.rankedCount)
    }

    @Test
    fun `scheme usage counts accumulate separately`() {
        val h = host()
        rank(h, sample(), scheme = WeightScheme.TEMPLE_FIRST)
        rank(h, sample(), scheme = WeightScheme.OFFERING_FIRST)
        assertEquals(1, h.stats.schemeAUsed)
        assertEquals(1, h.stats.schemeBUsed)
    }

    @Test
    fun `invalid count accumulates across batches`() {
        val h = host()
        rank(h, listOf(WeightEntry("X", -1, 1.0)))
        rank(h, listOf(WeightEntry("Y", 2, Double.NaN)))
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `zero max offering normalizes segment to zero`() {
        val h = host()
        rank(h, listOf(WeightEntry("X", 3, 0.0), WeightEntry("Y", 1, 0.0)))
        val x = h.report.all.first { it.id == "X" }
        assertEquals(0.0, x.normOffering, 1e-9)
        assertEquals(0.0, x.offeringContribution, 1e-9)
        assertTrue(x.normAlcove > 0.0)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        rank(h, sample())
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rankedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(1, snap["schemeAUsed"])
        assertEquals(0, snap["schemeBUsed"])
        assertEquals(3, snap["lastTopKSize"])
    }

    @Test
    fun `rank of known and unknown entry`() {
        val h = host()
        rank(h, sample())
        assertEquals(1, h.rankOf("A"))
        assertEquals(0, h.rankOf("Ghost"))
        assertEquals("A", h.topEntryId())
    }

    @Test
    fun `breakdown map carries two segment shares`() {
        val h = host()
        rank(h, sample())
        val row = h.report.all.first { it.id == "A" }
        val map = h.breakdown(row)
        assertEquals(0.6, map["alcoveContribution"] ?: 0.0, 1e-9)
        assertEquals(0.16, map["offeringContribution"] ?: 0.0, 1e-9)
        assertTrue((map["alcoveShare"] ?: 0.0) > 0.0)
    }

    @Test
    fun `flipped scheme is the opposite one`() {
        val h = host()
        rank(h, sample(), scheme = WeightScheme.TEMPLE_FIRST)
        assertEquals(WeightScheme.OFFERING_FIRST, h.flippedScheme())
    }

    @Test
    fun `scheme weights sum to one`() {
        assertEquals(1.0, WeightScheme.TEMPLE_FIRST.weightSum, 1e-9)
        assertEquals(1.0, WeightScheme.OFFERING_FIRST.weightSum, 1e-9)
    }

    @Test
    fun `rowOf returns known row and zero sentinel for unknown`() {
        val h = host()
        rank(h, sample())
        val known = h.rowOf("A")
        assertEquals("A", known.id)
        assertTrue(known.valid)
        assertEquals(1, known.rank)
        val sentinel = h.rowOf("Ghost")
        assertEquals("Ghost", sentinel.id)
        assertFalse(sentinel.valid)
        assertEquals(0, sentinel.rank)
        assertEquals(0.0, sentinel.total, 1e-9)
    }
}
