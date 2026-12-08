package io.legado.app.core.host.cashweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 库藏排序宿主测试：覆盖两套权重、TopK 切片、贡献分解、同分兜底、非法驳回、空态与幂等。
 * 断言只用 JUnit4 自带 Assert；不造随机数、不读系统钟。
 */
class CashWeightHostTest {

    private fun host() = CashWeightHost()

    private fun readyBatch(state: CashWeightState): CashWeightBatch {
        assertTrue(state is CashWeightState.Ready)
        return (state as CashWeightState.Ready).batch
    }

    @Test
    fun byCountScheme_prefersLargerCount() {
        val items = listOf(
            CashWeightItem("a", 10, 0.5),
            CashWeightItem("b", 5, 0.9),
        )
        val batch = readyBatch(host().dispatch(
            CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10)
        ))
        assertEquals("a", batch.ranked.first().item.id)
        assertEquals(1, batch.ranked.first().rank)
    }

    @Test
    fun byFinenessScheme_prefersHigherFineness() {
        val items = listOf(
            CashWeightItem("a", 10, 0.5),
            CashWeightItem("b", 5, 0.9),
        )
        val batch = readyBatch(host().dispatch(
            CashWeightAction.Rank(items, CashWeightScheme.BY_FINENESS, 10)
        ))
        assertEquals("b", batch.ranked.first().item.id)
    }

    @Test
    fun topKSlice_returnsAtMostK() {
        val items = (1..5).map { CashWeightItem("id$it", it.toLong(), 0.5) }
        val batch = readyBatch(host().dispatch(
            CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 3)
        ))
        assertEquals(3, batch.ranked.size)
    }

    @Test
    fun contributionSplitsCountAndFinenessParts() {
        val items = listOf(CashWeightItem("a", 10, 0.5))
        val batch = readyBatch(host().dispatch(
            CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10)
        ))
        val contribution = batch.ranked.first().contribution
        assertTrue(contribution.countPart > 0.0)
        assertTrue(contribution.finenessPart > 0.0)
        assertEquals(contribution.total, contribution.countPart + contribution.finenessPart, 1.0e-12)
    }

    @Test
    fun tieScore_breaksByIdAscending() {
        // 枚数与成色完全相同，分数并列；编号字典序升序兜底。
        val items = listOf(
            CashWeightItem("b", 4, 0.6),
            CashWeightItem("a", 4, 0.6),
        )
        val batch = readyBatch(host().dispatch(
            CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10)
        ))
        assertEquals("a", batch.ranked.first().item.id)
        assertEquals("b", batch.ranked[1].item.id)
    }

    @Test
    fun rejectedNegativeCount_stateDegraded() {
        val items = listOf(
            CashWeightItem("ok", 6, 0.7),
            CashWeightItem("bad", -2, 0.5),
        )
        val state = host().dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10))
        assertTrue(state is CashWeightState.Degraded)
        val batch = (state as CashWeightState.Degraded).batch
        assertEquals(1, batch.rejected.size)
        assertEquals("bad", batch.rejected.first().id)
    }

    @Test
    fun rejectedNanFineness_stateDegraded() {
        val items = listOf(
            CashWeightItem("ok", 6, 0.7),
            CashWeightItem("bad", 3, Double.NaN),
        )
        val state = host().dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10))
        assertTrue(state is CashWeightState.Degraded)
        assertEquals(1, (state as CashWeightState.Degraded).batch.rejected.size)
    }

    @Test
    fun rejectedOverOneFineness_stateDegraded() {
        val items = listOf(CashWeightItem("bad", 3, 1.5))
        val state = host().dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10))
        assertTrue(state is CashWeightState.Failed)
        assertEquals(CashWeightError.E_ALL_REJECTED, (state as CashWeightState.Failed).error)
    }

    @Test
    fun allRejected_failedWithW02() {
        val items = listOf(
            CashWeightItem("x", -1, 0.5),
            CashWeightItem("y", 2, Double.NaN),
        )
        val state = host().dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10))
        assertEquals(CashWeightError.E_ALL_REJECTED, (state as CashWeightState.Failed).error)
    }

    @Test
    fun emptyItems_stateEmpty() {
        val state = host().dispatch(
            CashWeightAction.Rank(emptyList(), CashWeightScheme.BY_COUNT, 10)
        )
        assertTrue(state is CashWeightState.Empty)
    }

    @Test
    fun topKZero_failedWithW03() {
        val items = listOf(CashWeightItem("a", 3, 0.5))
        val state = host().dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 0))
        assertEquals(CashWeightError.E_BAD_TOPK, (state as CashWeightState.Failed).error)
    }

    @Test
    fun topKNegative_failedWithW03() {
        val items = listOf(CashWeightItem("a", 3, 0.5))
        val state = host().dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, -4))
        assertEquals(CashWeightError.E_BAD_TOPK, (state as CashWeightState.Failed).error)
    }

    @Test
    fun repeatSameRank_isIdempotent() {
        val items = listOf(
            CashWeightItem("a", 8, 0.6),
            CashWeightItem("b", 5, 0.8),
        )
        val h = host()
        val first = readyBatch(h.dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10)))
        val second = readyBatch(h.dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10)))
        assertEquals(first.ranked.first().item.id, second.ranked.first().item.id)
        assertEquals(first.ranked.first().score, second.ranked.first().score, 1.0e-12)
    }

    @Test
    fun reset_returnsToIdleAndClearsTopScore() {
        val h = host()
        h.dispatch(CashWeightAction.Rank(
            listOf(CashWeightItem("a", 8, 0.6)), CashWeightScheme.BY_COUNT, 10
        ))
        h.dispatch(CashWeightAction.Reset)
        assertTrue(h.state() is CashWeightState.Idle)
        assertEquals(0.0, h.topScore(), 1.0e-12)
    }

    @Test
    fun freshHost_emptyStateReportsZeroTopScore() {
        val h = host()
        assertTrue(h.state() is CashWeightState.Idle)
        assertEquals(0.0, h.topScore(), 1.0e-12)
        assertTrue(h.lastBatch() == null)
    }

    @Test
    fun switchScheme_updatesCurrentScheme() {
        val h = host()
        h.dispatch(CashWeightAction.SwitchScheme(CashWeightScheme.BY_FINENESS))
        assertEquals(CashWeightScheme.BY_FINENESS, h.currentScheme())
    }

    @Test
    fun singleItem_countPartUsesFullNormalization() {
        val items = listOf(CashWeightItem("a", 7, 0.4))
        val batch = readyBatch(host().dispatch(
            CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10)
        ))
        val contribution = batch.ranked.first().contribution
        // 唯一条目即批内最大枚数，枚数归一为 1.0，枚数部分取满系数。
        assertEquals(0.7, contribution.countPart, 1.0e-12)
    }

    @Test
    fun rankNumbersAreOneBasedAndConsecutive() {
        val items = (1..4).map { CashWeightItem("id$it", it.toLong(), 0.5) }
        val batch = readyBatch(host().dispatch(
            CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 4)
        ))
        assertEquals(1, batch.ranked[0].rank)
        assertEquals(4, batch.ranked[3].rank)
    }

    @Test
    fun `fineness boundaries zero and one stay valid`() {
        val lower = readyBatch(host().dispatch(
            CashWeightAction.Rank(listOf(CashWeightItem("a", 6, 0.0)), CashWeightScheme.BY_COUNT, 10)
        ))
        assertEquals("a", lower.ranked.first().item.id)
        val upper = readyBatch(host().dispatch(
            CashWeightAction.Rank(listOf(CashWeightItem("b", 6, 1.0)), CashWeightScheme.BY_COUNT, 10)
        ))
        assertEquals("b", upper.ranked.first().item.id)
    }

    @Test
    fun `infinite fineness rejected`() {
        val items = listOf(
            CashWeightItem("ok", 6, 0.7),
            CashWeightItem("bad", 3, Double.POSITIVE_INFINITY)
        )
        val state = host().dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10))
        assertTrue(state is CashWeightState.Degraded)
        assertEquals(1, (state as CashWeightState.Degraded).batch.rejected.size)
    }

    @Test
    fun `ranked ids and rejected count read back`() {
        val h = host()
        val items = listOf(
            CashWeightItem("ok", 6, 0.7),
            CashWeightItem("bad", -2, 0.5)
        )
        h.dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10))
        assertEquals(listOf("ok"), h.rankedIds())
        assertEquals(1, h.rejectedCount())
    }

    @Test
    fun `top share splits parts and empty state zeros`() {
        val h = host()
        h.dispatch(CashWeightAction.Rank(
            listOf(CashWeightItem("ok", 6, 0.7)), CashWeightScheme.BY_COUNT, 10
        ))
        val share = h.topShare()
        assertTrue(share.countShare > 0.0)
        assertTrue(share.finenessShare > 0.0)
        val fresh = host()
        assertEquals(0.0, fresh.topShare().countShare, 1.0e-12)
        assertEquals(0.0, fresh.topShare().finenessShare, 1.0e-12)
    }

    @Test
    fun `stats accumulator records batch empty fail switch and reset`() {
        val acc = CashWeightStatsAccumulator()
        val h = host()
        val items = listOf(
            CashWeightItem("ok", 6, 0.7),
            CashWeightItem("bad", -2, 0.5)
        )
        val state = h.dispatch(CashWeightAction.Rank(items, CashWeightScheme.BY_COUNT, 10))
        acc.record((state as CashWeightState.Degraded).batch)
        acc.recordEmpty()
        acc.recordSwitch(CashWeightScheme.BY_FINENESS)
        var snap = acc.snapshot()
        assertEquals(1, snap.scoredItems)
        assertEquals(1, snap.rejectedItems)
        assertEquals(1, snap.degradedBatches)
        assertEquals(1, snap.emptyBatches)
        assertEquals(1, snap.schemeSwitches)
        assertEquals("成色优先", snap.lastSchemeLabel)
        acc.reset()
        snap = acc.snapshot()
        assertEquals(0, snap.totalBatches)
        assertEquals(0, snap.rejectedItems)
    }

    @Test
    fun `failed state resets back to idle`() {
        val h = host()
        h.dispatch(CashWeightAction.Rank(
            listOf(CashWeightItem("a", 3, 1.5)), CashWeightScheme.BY_COUNT, 10
        ))
        h.dispatch(CashWeightAction.Reset)
        assertTrue(h.state() is CashWeightState.Idle)
    }
}
