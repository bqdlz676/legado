package io.legado.app.core.host.wickweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 灯位双权重排序测试：覆盖正常排序、TopK 切片、贡献分解、边界（空/0/极大/NaN）、非法入参与幂等。
 * 口径：分数断言按方案权重复算贡献分解，不直接比浮点排名快照。
 */
class WickWeightHostTest {

    private val host = WickWeightHost()

    private fun sampleItems(): List<WickWeightInput> = listOf(
        WickWeightInput("A", 10.0, 5.0),
        WickWeightInput("B", 20.0, 8.0),
        WickWeightInput("C", 15.0, 2.0)
    )

    @Test
    fun higherIllumRanksFirstUnderIllumScheme() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        assertTrue(result.isValid)
        assertEquals("B", result.topK.first().lampId)
    }

    @Test
    fun lowerLossRanksFirstUnderLossScheme() {
        val result = host.rank(sampleItems(), WeightScheme.LOSS_FIRST, 3)
        assertTrue(result.isValid)
        assertEquals("C", result.topK.first().lampId)
    }

    @Test
    fun topKSizeEqualsK() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 2)
        assertEquals(2, result.topK.size)
    }

    @Test
    fun scoreMatchesWeightedBreakdown() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        val item = result.items.first()
        val expected = WeightScheme.ILLUM_FIRST.illumWeight * item.illumPart +
            WeightScheme.ILLUM_FIRST.lossWeight * item.lossPart
        assertEquals(expected, item.score, 1.0e-12)
    }

    @Test
    fun emptyListReturnsInvalid() {
        val result = host.rank(emptyList(), WeightScheme.ILLUM_FIRST, 3)
        assertFalse(result.isValid)
        assertEquals(WickWeightResult.ERR_EMPTY, result.errorCode)
    }

    @Test
    fun kGreaterThanSizeReturnsAll() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 99)
        assertEquals(3, result.topK.size)
    }

    @Test
    fun kZeroReturnsEmpty() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 0)
        assertTrue(result.isValid)
        assertTrue(result.topK.isEmpty())
    }

    @Test
    fun twoSchemesProduceDifferentOrder() {
        val illum = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        val loss = host.rank(sampleItems(), WeightScheme.LOSS_FIRST, 3)
        assertFalse(illum.topK.map { it.lampId } == loss.topK.map { it.lampId })
    }

    @Test
    fun equalInputsKeepStableOrder() {
        val items = listOf(
            WickWeightInput("Z", 10.0, 5.0),
            WickWeightInput("A", 10.0, 5.0)
        )
        val result = host.rank(items, WeightScheme.ILLUM_FIRST, 2)
        assertEquals("A", result.items.first().lampId)
        assertEquals("Z", result.items.last().lampId)
    }

    @Test
    fun nanIllumRejected() {
        val items = listOf(WickWeightInput("A", Double.NaN, 5.0))
        val result = host.rank(items, WeightScheme.ILLUM_FIRST, 1)
        assertFalse(result.isValid)
        assertEquals(WickWeightResult.ERR_NAN, result.errorCode)
    }

    @Test
    fun negativeLossRejected() {
        val items = listOf(WickWeightInput("A", 10.0, -1.0))
        val result = host.rank(items, WeightScheme.LOSS_FIRST, 1)
        assertFalse(result.isValid)
        assertEquals(WickWeightResult.ERR_NEGATIVE, result.errorCode)
    }

    @Test
    fun rankIsIdempotent() {
        val first = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        val second = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        assertEquals(first.items.map { it.lampId }, second.items.map { it.lampId })
    }

    @Test
    fun ranksStartAtOneContinuous() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        assertEquals(listOf(1, 2, 3), result.items.map { it.rank })
    }

    @Test
    fun bestIllumGetsIllumPartOne() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        val bestIllum = result.items.maxByOrNull { it.illum }
        assertNotNull(bestIllum)
        assertEquals(1.0, bestIllum!!.illumPart, 1.0e-12)
    }

    @Test
    fun bestLossGetsLossPartOne() {
        val result = host.rank(sampleItems(), WeightScheme.LOSS_FIRST, 3)
        val bestLoss = result.items.minByOrNull { it.loss }
        assertNotNull(bestLoss)
        assertEquals(1.0, bestLoss!!.lossPart, 1.0e-12)
    }

    @Test
    fun breakdownMatchesItemParts() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        val item = result.items.first()
        val pair = host.breakdown(item)
        assertEquals(item.illumPart, pair.first, 1.0e-12)
        assertEquals(item.lossPart, pair.second, 1.0e-12)
    }

    @Test
    fun rerankTopKSlices() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        val slice = host.rerankTopK(result, 1)
        assertEquals(1, slice.size)
        assertEquals(result.items.first().lampId, slice.first().lampId)
    }

    // 主路径：照度 0.0、损耗 0.0 压非负下限等号，合法入榜，不判负值。
    @Test
    fun zeroIllumLossAcceptedLowerBound() {
        val items = listOf(WickWeightInput("A", 0.0, 0.0))
        val result = host.rank(items, WeightScheme.ILLUM_FIRST, 1)
        assertTrue(result.isValid)
    }

    // 边界：批次内最低照度条目归一化照度贡献落零等号（下限不钳成满分）。
    @Test
    fun lowestIllumPartZeroLowerBound() {
        val result = host.rank(sampleItems(), WeightScheme.ILLUM_FIRST, 3)
        val lowest = result.items.minByOrNull { it.illum }
        assertNotNull(lowest)
        assertEquals(0.0, lowest!!.illumPart, 1.0e-12)
    }
}
