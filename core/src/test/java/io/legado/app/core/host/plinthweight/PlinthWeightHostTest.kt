package io.legado.app.core.host.plinthweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 础·承重权重单测：正常（两套口径排序 / 贡献占比）、边界（0 / 1 / 极大 / 全零）、
 * 非法（NaN / 负数 / K 非法）、幂等与空态六类齐，断言均为具体值。
 */
class PlinthWeightHostTest {

    private val host = PlinthWeightHost()
    private val funnel = PlinthWeightStatsFunnel()

    private fun samples() = listOf(
        WeightSample(span = 3.0, load = 10.0),
        WeightSample(span = 5.0, load = 4.0),
        WeightSample(span = 2.0, load = 8.0),
    )

    @Test
    fun `span scheme ranks members by span descending`() {
        val state = host.rank(samples(), WeightScheme.BY_SPAN, 3, 1700000001000L)
        assertTrue(state is WeightState.Ready)
        val entries = (state as WeightState.Ready).model.entries
        assertEquals(5.0, entries[0].weight, 1e-9)
        assertEquals(3.0, entries[1].weight, 1e-9)
        assertEquals(2.0, entries[2].weight, 1e-9)
    }

    @Test
    fun `load scheme ranks members by load descending`() {
        val state = host.rank(samples(), WeightScheme.BY_LOAD, 3, 1700000001001L)
        val entries = (state as WeightState.Ready).model.entries
        assertEquals(10.0, entries[0].weight, 1e-9)
        assertEquals(8.0, entries[1].weight, 1e-9)
        assertEquals(4.0, entries[2].weight, 1e-9)
    }

    @Test
    fun `contribution shares sum to one`() {
        val model = (host.rank(samples(), WeightScheme.BY_SPAN, 3, 1700000001002L) as WeightState.Ready).model
        assertEquals(1.0, model.entries.sumOf { it.share }, 1e-9)
    }

    @Test
    fun `empty sample list lands in empty state`() {
        val state = host.rank(emptyList(), WeightScheme.BY_SPAN, 3, 1700000001003L)
        assertTrue(state is WeightState.Empty)
        assertEquals("sample_list_empty", (state as WeightState.Empty).reason)
    }

    @Test
    fun `negative span fails with index`() {
        val state = host.rank(listOf(WeightSample(-1.0, 4.0)), WeightScheme.BY_SPAN, 3, 1700000001004L)
        val failed = state as WeightState.Failed
        assertEquals("span_negative", failed.reason)
        assertEquals(0, failed.index)
    }

    @Test
    fun `NaN span fails with index`() {
        val state = host.rank(
            listOf(WeightSample(3.0, 4.0), WeightSample(Double.NaN, 4.0)),
            WeightScheme.BY_SPAN,
            3,
            1700000001005L,
        )
        assertEquals("span_nan", (state as WeightState.Failed).reason)
    }

    @Test
    fun `negative load fails with index`() {
        val state = host.rank(listOf(WeightSample(3.0, -2.0)), WeightScheme.BY_LOAD, 3, 1700000001006L)
        assertEquals("load_negative", (state as WeightState.Failed).reason)
    }

    @Test
    fun `topK larger than sample count degrades and clamps`() {
        val state = host.rank(samples(), WeightScheme.BY_SPAN, 5, 1700000001007L)
        assertTrue(state is WeightState.Degraded)
        val model = (state as WeightState.Degraded).model
        assertEquals("k_clamped", state.reason)
        assertEquals(3, model.topK.size)
    }

    @Test
    fun `topK below one fails`() {
        val state = host.rank(samples(), WeightScheme.BY_SPAN, 0, 1700000001008L)
        assertEquals("top_k_invalid", (state as WeightState.Failed).reason)
    }

    @Test
    fun `all zero weights degrade with zero shares`() {
        val zero = listOf(WeightSample(0.0, 0.0), WeightSample(0.0, 0.0))
        val state = host.rank(zero, WeightScheme.BY_SPAN, 2, 1700000001009L)
        assertTrue(state is WeightState.Degraded)
        val model = (state as WeightState.Degraded).model
        assertEquals("all_weights_zero", state.reason)
        assertTrue(model.entries.all { it.share == 0.0 })
    }

    @Test
    fun `tie weights keep original index order`() {
        val tied = listOf(WeightSample(4.0, 1.0), WeightSample(4.0, 2.0))
        val model = (host.rank(tied, WeightScheme.BY_SPAN, 2, 1700000001010L) as WeightState.Ready).model
        assertEquals(1, model.entries[0].rank)
        assertEquals(2, model.entries[1].rank)
    }

    @Test
    fun `ranking is idempotent for the same input`() {
        val first = host.rank(samples(), WeightScheme.BY_LOAD, 3, 1700000001011L)
        val second = host.rank(samples(), WeightScheme.BY_LOAD, 3, 1700000001011L)
        assertEquals(first, second)
    }

    @Test
    fun `total weight equals sum of per sample weights`() {
        val model = (host.rank(samples(), WeightScheme.BY_LOAD, 3, 1700000001012L) as WeightState.Ready).model
        assertEquals(22.0, model.totalWeight, 1e-9)
        assertEquals(22.0, model.entries.sumOf { it.weight }, 1e-9)
    }

    @Test
    fun `funnel tallies four states and scheme counts`() {
        val items = listOf(
            host.rank(samples(), WeightScheme.BY_SPAN, 3, 1700000001013L),
            host.rank(listOf(WeightSample(0.0, 0.0)), WeightScheme.BY_LOAD, 1, 1700000001014L),
            host.rank(emptyList(), WeightScheme.BY_SPAN, 1, 1700000001015L),
            host.rank(listOf(WeightSample(-1.0, 1.0)), WeightScheme.BY_SPAN, 1, 1700000001016L),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(1, stats.failed)
        // 方案计数只随 Ready/Degraded 条目计（PlinthWeightStats.kt L54-59）：BY_SPAN 仅第 1 条 Ready，Empty/Failed 两条不计方案。
        assertEquals(1, stats.spanSchemeCount)
        assertEquals(1, stats.loadSchemeCount)
        assertEquals(1, stats.zeroWeightCount)
    }

    @Test
    fun `empty funnel reports zero snapshot keys`() {
        val snapshot = PlinthWeightStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["spanSchemeCount"])
        assertEquals(0, snapshot["loadSchemeCount"])
    }
}
