package io.legado.app.core.host.sieveweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 双权重排序测试：覆盖 TopK、方案切换、贡献分解、空态与非法入参截断。 */
class SieveWeightHostTest {

    private val host = SieveWeightHost()
    private val stats = SieveWeightStats()

    private val records = listOf(
        BatchRecord("r1", 90.0, 10.0),
        BatchRecord("r2", 70.0, 30.0),
        BatchRecord("r3", 95.0, 5.0)
    )

    @Test
    fun topKDescending() {
        val ranked = host.rank(records, WeightScheme.BALANCED, 2)
        assertEquals(2, ranked.size)
        assertTrue(ranked[0].breakdown.total >= ranked[1].breakdown.total)
    }

    @Test
    fun twoSchemesSwitchable() {
        val record = BatchRecord("x", 100.0, 0.0)
        val balanced = host.score(record, WeightScheme.BALANCED)
        val purityFirst = host.score(record, WeightScheme.PURITY_FIRST)
        assertTrue(purityFirst.total > balanced.total)
    }

    @Test
    fun breakdownSegmentsSumTotal() {
        val b = host.score(records[0], WeightScheme.BALANCED)
        assertEquals(b.total, b.purityContrib + b.lossContrib, 1e-12)
    }

    @Test
    fun highPurityLowLossRanksFirst() {
        val ranked = host.rankAll(records, WeightScheme.BALANCED)
        assertEquals("r3", ranked.first().record.id)
    }

    @Test
    fun emptyListReturnsEmpty() {
        assertTrue(host.rankAll(emptyList(), WeightScheme.BALANCED).isEmpty())
    }

    @Test
    fun kExceedsSizeReturnsAll() {
        val ranked = host.rank(records, WeightScheme.BALANCED, 99)
        assertEquals(3, ranked.size)
    }

    @Test
    fun kZeroReturnsEmpty() {
        assertTrue(host.rank(records, WeightScheme.BALANCED, 0).isEmpty())
    }

    @Test
    fun nanPurityTreatedZeroNoThrow() {
        val b = host.score(BatchRecord("n", Double.NaN, Double.NaN), WeightScheme.BALANCED)
        assertTrue(b.total.isFinite())
        assertEquals(0.0, b.purityContrib, 1e-12)
    }

    @Test
    fun idempotentRank() {
        val first = host.rankAll(records, WeightScheme.PURITY_FIRST)
        val second = host.rankAll(records, WeightScheme.PURITY_FIRST)
        assertEquals(first.map { it.record.id }, second.map { it.record.id })
    }

    @Test
    fun scoreBothInRange() {
        val (a, b) = host.scoreBoth(records[1])
        assertTrue(a.total in -1.0..1.0)
        assertTrue(b.total in -1.0..1.0)
    }

    @Test
    fun statsAveragePurity() {
        assertEquals(85.0, stats.averagePurity(records), 1e-9)
    }

    @Test
    fun statsEmptyDeterministic() {
        val summary = stats.summarize(host, emptyList())
        assertEquals(0, summary.count)
        assertEquals(0.0, summary.avgPurity, 1e-9)
        assertEquals(0.0, summary.avgScoreBalanced, 1e-9)
    }

    @Test
    fun lossSegmentNegative() {
        val b = host.score(BatchRecord("l", 50.0, 40.0), WeightScheme.BALANCED)
        assertTrue(b.lossContrib < 0.0)
    }

    @Test
    fun rankStartsAtOne() {
        val ranked = host.rankAll(records, WeightScheme.BALANCED)
        assertEquals(1, ranked.first().rank)
        assertEquals(3, ranked.last().rank)
    }

    @Test
    fun illegalPurityClamped() {
        val b = host.score(BatchRecord("z", 150.0, -20.0), WeightScheme.BALANCED)
        assertTrue(b.purityContrib <= WeightScheme.BALANCED.purityWeight + 1e-9)
        assertTrue(b.total.isFinite())
    }

    @Test
    fun schemeGapNonNegative() {
        assertTrue(host.schemeGap(records[0]) >= 0.0)
    }

    /** 合格门槛边界：净度恰为下限 85、损失恰为上限 10，两条判定都是闭区间，应收下。 */
    @Test
    fun qualifyBoundaryValuesAccepted() {
        // 手算：purity=85.0 不满足 <85；loss=10.0 不满足 >10 → 走 else 合格。
        val q = host.qualify(BatchRecord("edge", 85.0, 10.0))
        assertTrue(q.qualified)
        assertEquals("qualified", q.reason)
    }

    /** 净度恰低于下限：差 0.1 即不入选，原因键为 purity_below_floor。 */
    @Test
    fun purityJustBelowFloorRejected() {
        // 手算：purity=84.9 <85 先于损失闸拦截 → false；loss=5.0 在上限内。
        val q = host.qualify(BatchRecord("low", 84.9, 5.0))
        assertTrue(!q.qualified)
        assertEquals("purity_below_floor", q.reason)
    }

    /** 损失恰高于上限：10.01 >10 落损失闸，原因键为 loss_above_ceiling；净度已达下限。 */
    @Test
    fun lossJustAboveCeilingRejected() {
        // 手算：purity=90.0 不满足 <85；loss=10.01 >10 命中损失闸 → false。
        val q = host.qualify(BatchRecord("high", 90.0, 10.01))
        assertTrue(!q.qualified)
        assertEquals("loss_above_ceiling", q.reason)
    }
}
