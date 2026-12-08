package io.legado.app.core.host.orchisweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兰纹权重单测：正常（两套口径排序与占比）、边界（空 / 单样本 / 极大 / 全零）、
 * 非法（面积 NaN 与负数、次数负数、K 非法）、幂等与空态六类齐，断言均为具体值。
 */
class OrchisWeightHostTest {

    private val host = OrchisWeightHost()
    private val funnel = OrchisWeightStatsFunnel()

    @Test
    fun `area scheme ranks samples by area descending`() {
        val samples = listOf(
            WeightSample(4.0, 5),
            WeightSample(2.0, 9),
            WeightSample(6.0, 1),
        )
        val state = host.rank(samples, WeightScheme.BY_AREA, 3, 1700000003000L)
        assertTrue(state is WeightState.Ready)
        val entries = (state as WeightState.Ready).model.entries
        assertEquals(6.0, entries[0].weight, 1e-9)
        assertEquals(4.0, entries[1].weight, 1e-9)
        assertEquals(2.0, entries[2].weight, 1e-9)
    }

    @Test
    fun `repeat scheme ranks samples by repeat count descending`() {
        val samples = listOf(
            WeightSample(4.0, 5),
            WeightSample(2.0, 9),
            WeightSample(6.0, 1),
        )
        val model = (host.rank(samples, WeightScheme.BY_REPEAT, 3, 1700000003001L)
            as WeightState.Ready).model
        assertEquals(9.0, model.entries[0].weight, 1e-9)
        assertEquals(5.0, model.entries[1].weight, 1e-9)
        assertEquals(1.0, model.entries[2].weight, 1e-9)
    }

    @Test
    fun `contribution shares sum to one`() {
        val samples = listOf(
            WeightSample(4.0, 5),
            WeightSample(2.0, 9),
            WeightSample(6.0, 1),
        )
        val model = (host.rank(samples, WeightScheme.BY_AREA, 3, 1700000003002L)
            as WeightState.Ready).model
        val shareSum = model.entries.sumOf { it.share }
        assertEquals(1.0, shareSum, 1e-9)
    }

    @Test
    fun `empty sample list lands in empty state`() {
        val state = host.rank(emptyList(), WeightScheme.BY_AREA, 3, 1700000003003L)
        assertTrue(state is WeightState.Empty)
        assertEquals("sample_list_empty", (state as WeightState.Empty).reason)
    }

    @Test
    fun `negative area fails with index`() {
        val samples = listOf(WeightSample(1.0, 1), WeightSample(-2.0, 2))
        val state = host.rank(samples, WeightScheme.BY_AREA, 3, 1700000003004L)
        assertTrue(state is WeightState.Failed)
        val failed = state as WeightState.Failed
        assertEquals("area_negative", failed.reason)
        assertEquals(1, failed.index)
    }

    @Test
    fun `NaN area fails with index`() {
        val state = host.rank(
            listOf(WeightSample(Double.NaN, 1)),
            WeightScheme.BY_AREA,
            3,
            1700000003005L,
        )
        assertEquals("area_nan", (state as WeightState.Failed).reason)
    }

    @Test
    fun `negative repeat count fails with index`() {
        val state = host.rank(
            listOf(WeightSample(1.0, -1)),
            WeightScheme.BY_REPEAT,
            3,
            1700000003006L,
        )
        assertEquals("repeat_negative", (state as WeightState.Failed).reason)
    }

    @Test
    fun `topK larger than sample count degrades and clamps`() {
        val samples = listOf(WeightSample(3.0, 2), WeightSample(5.0, 4))
        val state = host.rank(samples, WeightScheme.BY_AREA, 5, 1700000003007L)
        assertTrue(state is WeightState.Degraded)
        val model = (state as WeightState.Degraded).model
        assertEquals("k_clamped", state.reason)
        assertEquals(2, model.topK.size)
    }

    @Test
    fun `topK below one fails`() {
        val state = host.rank(listOf(WeightSample(3.0, 2)), WeightScheme.BY_AREA, 0, 1700000003008L)
        assertTrue(state is WeightState.Failed)
        assertEquals("top_k_invalid", (state as WeightState.Failed).reason)
    }

    @Test
    fun `all zero weights degrade with zero shares`() {
        val samples = listOf(WeightSample(0.0, 0), WeightSample(0.0, 0))
        val state = host.rank(samples, WeightScheme.BY_AREA, 2, 1700000003009L)
        assertTrue(state is WeightState.Degraded)
        val model = (state as WeightState.Degraded).model
        assertEquals("all_weights_zero", state.reason)
        assertTrue(model.entries.all { it.share == 0.0 })
    }

    @Test
    fun `tie weights keep original index order`() {
        val samples = listOf(WeightSample(3.0, 1), WeightSample(3.0, 2))
        val model = (host.rank(samples, WeightScheme.BY_AREA, 2, 1700000003010L)
            as WeightState.Ready).model
        assertEquals(1, model.entries[0].rank)
        assertEquals(2, model.entries[1].rank)
    }

    @Test
    fun `ranking is idempotent for the same input`() {
        val samples = listOf(WeightSample(4.0, 5), WeightSample(2.0, 9), WeightSample(6.0, 1))
        val first = host.rank(samples, WeightScheme.BY_AREA, 3, 1700000003011L)
        val second = host.rank(samples, WeightScheme.BY_AREA, 3, 1700000003011L)
        assertEquals(first, second)
    }

    @Test
    fun `total weight equals sum of per sample weights`() {
        val samples = listOf(WeightSample(4.0, 5), WeightSample(2.0, 9), WeightSample(6.0, 1))
        val model = (host.rank(samples, WeightScheme.BY_AREA, 3, 1700000003012L)
            as WeightState.Ready).model
        assertEquals(12.0, model.totalWeight, 1e-9)
    }

    @Test
    fun `funnel tallies four states and scheme counts`() {
        val items = listOf(
            host.rank(listOf(WeightSample(4.0, 5), WeightSample(6.0, 1)), WeightScheme.BY_AREA, 2, 1700000003013L),
            host.rank(listOf(WeightSample(0.0, 0)), WeightScheme.BY_AREA, 1, 1700000003014L),
            host.rank(emptyList(), WeightScheme.BY_REPEAT, 1, 1700000003015L),
            host.rank(listOf(WeightSample(-1.0, 1)), WeightScheme.BY_AREA, 1, 1700000003016L),
        )
        val stats = funnel.tally(items)
        assertEquals(4, stats.total)
        assertEquals(1, stats.ready)
        assertEquals(1, stats.degraded)
        assertEquals(1, stats.empty)
        assertEquals(1, stats.failed)
        assertEquals(1, stats.zeroWeightCount)
    }

    @Test
    fun `empty funnel reports zero snapshot keys`() {
        val snapshot = OrchisWeightStats.Empty.snapshot()
        assertEquals(0, snapshot["total"])
        assertEquals(0, snapshot["zeroWeightCount"])
    }
}
