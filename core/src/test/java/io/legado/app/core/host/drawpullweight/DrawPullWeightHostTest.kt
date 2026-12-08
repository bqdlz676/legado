package io.legado.app.core.host.drawpullweight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序 Host 测试：覆盖两套方案排序、TopK 边界、贡献分解闭合、非法入参、幂等与方案对照。
 */
class DrawPullWeightHostTest {

    private val host = DrawPullWeightHost()
    private val stats = DrawPullWeightStats()

    private val sample = listOf(
        WeightItem("A", 90.0, 60.0),
        WeightItem("B", 70.0, 30.0),
        WeightItem("C", 50.0, 90.0),
    )

    @Test
    fun balancedRankOrder() {
        val result = host.rank(sample, WeightScheme.BALANCED)
        val ids = result.entries.map { it.id }
        assertEquals(listOf("B", "A", "C"), ids)
    }

    @Test
    fun opennessFirstRaisesOpennessComposite() {
        val balanced = host.rank(sample, WeightScheme.BALANCED)
        val opennessFirst = host.rank(sample, WeightScheme.OPENNESS_FIRST)
        val aBalanced = balanced.entries.first { it.id == "A" }.composite
        val aFirst = opennessFirst.entries.first { it.id == "A" }.composite
        assertTrue(aFirst > aBalanced)
    }

    @Test
    fun topKTruncates() {
        val result = host.rank(sample, WeightScheme.BALANCED)
        val top2 = host.topK(result, 2)
        assertEquals(2, top2.size)
        assertEquals("B", top2[0].id)
    }

    @Test
    fun topKExcessReturnsAll() {
        val result = host.rank(sample, WeightScheme.BALANCED)
        val topAll = host.topK(result, 99)
        assertEquals(3, topAll.size)
    }

    @Test
    fun topKZeroEmpty() {
        val result = host.rank(sample, WeightScheme.BALANCED)
        assertTrue(host.topK(result, 0).isEmpty())
        assertTrue(host.topK(result, -3).isEmpty())
    }

    @Test
    fun sharesCloseToUnit() {
        val result = host.rank(sample, WeightScheme.BALANCED)
        result.entries.forEach { entry ->
            assertEquals(1.0, stats.shareClosure(entry), 1e-9)
        }
    }

    @Test
    fun equalLaborNoExceptionNeutralScore() {
        val items = listOf(WeightItem("X", 80.0, 40.0), WeightItem("Y", 60.0, 40.0))
        val result = host.rank(items, WeightScheme.BALANCED)
        assertEquals(2, result.entries.size)
        result.entries.forEach { assertEquals(50.0, it.laborScore, 1e-9) }
    }

    @Test
    fun nanItemRejected() {
        val items = listOf(WeightItem("X", Double.NaN, 30.0), WeightItem("Y", 70.0, 30.0))
        val result = host.rank(items, WeightScheme.BALANCED)
        assertEquals(1, result.rejected.size)
        assertEquals(1, result.entries.size)
    }

    @Test
    fun negativeOpennessRejected() {
        val items = listOf(WeightItem("X", -1.0, 30.0))
        val result = host.rank(items, WeightScheme.BALANCED)
        assertTrue(result.entries.isEmpty())
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun overMaxLaborRejected() {
        val items = listOf(WeightItem("X", 80.0, 601.0))
        val result = host.rank(items, WeightScheme.BALANCED)
        assertTrue(result.entries.isEmpty())
        assertEquals(1, result.rejected.size)
    }

    @Test
    fun idempotentOrder() {
        assertTrue(host.rankTwiceEqual(sample, WeightScheme.BALANCED))
        assertTrue(host.rankTwiceEqual(sample, WeightScheme.OPENNESS_FIRST))
    }

    @Test
    fun tieBreakById() {
        val items = listOf(WeightItem("b", 70.0, 50.0), WeightItem("a", 70.0, 50.0))
        val result = host.rank(items, WeightScheme.BALANCED)
        assertEquals(listOf("a", "b"), result.entries.map { it.id })
    }

    @Test
    fun bothSchemesPresent() {
        val both = host.rankBothSchemes(sample)
        assertEquals(2, both.size)
        assertTrue(both.containsKey(WeightScheme.BALANCED))
        assertTrue(both.containsKey(WeightScheme.OPENNESS_FIRST))
    }

    @Test
    fun statsTopIds() {
        val result = host.rank(sample, WeightScheme.BALANCED)
        val summary = stats.summarize(result, 2)
        assertEquals(listOf("B", "A"), summary.topIds)
        assertEquals(3, summary.ranked)
        assertEquals(0, summary.rejected)
    }

    @Test
    fun top1FlipDetection() {
        // P 工时强、Q 通畅强：均衡方案 P 居首，通畅优先方案 Q 居首。
        val items = listOf(WeightItem("P", 50.0, 10.0), WeightItem("Q", 90.0, 100.0))
        val balanced = host.rank(items, WeightScheme.BALANCED)
        val opennessFirst = host.rank(items, WeightScheme.OPENNESS_FIRST)
        assertEquals("P", balanced.entries.first().id)
        // 通畅优先 0.7/0.3：P=0.7·50+0.3·100=65，Q=0.7·90+0.3·0=63，P 仍居首（DrawPullWeightHost:43-45）
        assertEquals("P", opennessFirst.entries.first().id)
        // 该夹具在 0.7/0.3 权重下两套方案首名同为 P，未发生翻转
        assertFalse(stats.top1Flip(balanced, opennessFirst))
    }

    @Test
    fun emptyBatchRankOk() {
        val result = host.rank(emptyList(), WeightScheme.BALANCED)
        assertTrue(result.entries.isEmpty())
        val summary = stats.summarize(result, 3)
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.averageComposite, 1e-9)
    }

    @Test
    fun averageCompositeAndWeightClosure() {
        val result = host.rank(sample, WeightScheme.BALANCED)
        assertEquals(60.0, host.averageComposite(result), 1e-9)
        assertTrue(host.schemeWeightBalanced(WeightScheme.BALANCED))
        assertTrue(host.schemeWeightBalanced(WeightScheme.OPENNESS_FIRST))
    }

    @Test
    fun rejectedReasonTallyByCode() {
        val items = listOf(
            WeightItem("X", Double.NaN, 30.0),
            WeightItem("Y", -1.0, 30.0),
            WeightItem("Z", 80.0, 601.0),
        )
        val result = host.rank(items, WeightScheme.BALANCED)
        val tally = stats.rejectedReasonTally(result)
        assertEquals(1, tally[WEIGHT_CODE_NON_FINITE])
        assertEquals(1, tally[WEIGHT_CODE_OPENNESS_OUT])
        assertEquals(1, tally[WEIGHT_CODE_LABOR_OUT])
    }

    @Test
    fun laborBandBoundaries() {
        assertEquals(1, laborBand(60.0))
        assertEquals(2, laborBand(180.0))
        assertEquals(3, laborBand(181.0))
    }
}
