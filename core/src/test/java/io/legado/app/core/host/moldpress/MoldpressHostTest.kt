package io.legado.app.core.host.moldpress

import io.legado.app.core.host.moldpress.MoldpressModel.Companion.CODE_NONFINITE
import io.legado.app.core.host.moldpress.MoldpressModel.Companion.CODE_OK
import io.legado.app.core.host.moldpress.MoldpressModel.Companion.CODE_PIECE_NEG
import io.legado.app.core.host.moldpress.MoldpressModel.Companion.CODE_QUALITY_OUT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双权重排序测试：覆盖两套方案公式、归一裁剪、非法入参、贡献分解、TopK 与空态。
 * 复合分口径：只数段贡献 + 品相段贡献；占比两段互补。
 */
class MoldpressHostTest {

    private val host = MoldpressHost()
    private val aggregator = MoldpressStatsAggregator()

    @Test
    fun balanced_compositeFormula() {
        val model = host.evaluate("A", 300, 80.0, WeightScheme.BALANCED)
        assertEquals(CODE_OK, model.code)
        assertEquals(0.7, model.composite, 1e-9)
        assertEquals(0.3, model.pieceContrib, 1e-9)
        assertEquals(0.4, model.qualityContrib, 1e-9)
    }

    @Test
    fun qualityFirst_compositeFormula() {
        val model = host.evaluate("A", 300, 80.0, WeightScheme.QUALITY_FIRST)
        assertEquals(0.73, model.composite, 1e-9)
    }

    @Test
    fun pieceRatio_cappedAtCap() {
        val model = host.evaluate("B", 800, 60.0, WeightScheme.BALANCED)
        assertEquals(1.0, model.pieceRatio, 1e-9)
    }

    @Test
    fun qualityOver100_clipped() {
        val model = host.evaluate("C", 100, 120.0, WeightScheme.BALANCED)
        assertEquals(CODE_QUALITY_OUT, model.code)
        assertEquals(100.0, model.qualityScore, 1e-9)
    }

    @Test
    fun negativePiece_rejected() {
        val model = host.evaluate("D", -5, 80.0, WeightScheme.BALANCED)
        assertEquals(CODE_PIECE_NEG, model.code)
        assertEquals(0, model.pieceCount)
    }

    @Test
    fun nanQuality_rejectedNoThrow() {
        val model = host.evaluate("E", 100, Double.NaN, WeightScheme.BALANCED)
        assertEquals(CODE_NONFINITE, model.code)
    }

    @Test
    fun negativeQuality_rejectedAndClipped() {
        val model = host.evaluate("F", 100, -10.0, WeightScheme.BALANCED)
        assertEquals(CODE_QUALITY_OUT, model.code)
        assertEquals(0.0, model.qualityScore, 1e-9)
    }

    @Test
    fun shares_sumToOne() {
        val model = host.evaluate("G", 300, 80.0, WeightScheme.BALANCED)
        assertEquals(1.0, model.pieceShare + model.qualityShare, 1e-9)
    }

    @Test
    fun rank_descendingByComposite() {
        val inputs = listOf(
            MoldpressInput("A", 300, 80.0),
            MoldpressInput("B", 100, 60.0),
            MoldpressInput("C", 500, 95.0)
        )
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 10)
        assertTrue(stats.ranked.first().composite >= stats.ranked.last().composite)
    }

    @Test
    fun topK_truncatedToK() {
        val inputs = listOf(
            MoldpressInput("A", 300, 80.0),
            MoldpressInput("B", 100, 60.0),
            MoldpressInput("C", 500, 95.0)
        )
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 2)
        assertEquals(2, stats.topK.size)
    }

    @Test
    fun topK_exceedSize_returnsAll() {
        val inputs = listOf(MoldpressInput("A", 300, 80.0))
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 5)
        assertEquals(1, stats.topK.size)
    }

    @Test
    fun topK_nonPositive_empty() {
        val inputs = listOf(MoldpressInput("A", 300, 80.0))
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 0)
        assertTrue(stats.topK.isEmpty())
    }

    @Test
    fun invalidExcludedFromRanked() {
        val inputs = listOf(
            MoldpressInput("A", 300, 80.0),
            MoldpressInput("B", -5, 80.0),
            MoldpressInput("C", 100, Double.NaN)
        )
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 10)
        assertEquals(3, stats.count)
        assertEquals(1, stats.validCount)
    }

    @Test
    fun switchScheme_compositeChanges() {
        val base = host.evaluate("H", 300, 80.0, WeightScheme.BALANCED)
        val switched = host.switchScheme(base, WeightScheme.QUALITY_FIRST)
        assertTrue(kotlin.math.abs(switched.composite - base.composite) > 1e-9)
    }

    @Test
    fun schemeComparison_returnsTwoIds() {
        val inputs = listOf(
            MoldpressInput("A", 300, 80.0),
            MoldpressInput("B", 100, 95.0)
        )
        val (balancedTop, qualityTop) = aggregator.schemeComparison(host, inputs)
        assertTrue(balancedTop.isNotEmpty())
        assertTrue(qualityTop.isNotEmpty())
    }

    @Test
    fun emptyStats_allZero() {
        val stats = aggregator.summarize(emptyList(), 3)
        assertEquals(0, stats.count)
        assertTrue(stats.ranked.isEmpty())
        assertEquals(0.0, stats.bestComposite, 1e-9)
    }

    @Test
    fun contributionBalanced_true() {
        val model = host.evaluate("I", 200, 70.0, WeightScheme.BALANCED)
        assertTrue(host.contributionBalanced(model))
    }

    @Test
    fun batchShares_complementary() {
        val inputs = listOf(
            MoldpressInput("A", 300, 80.0),
            MoldpressInput("B", 100, 60.0)
        )
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 10)
        assertEquals(1.0, stats.batchPieceShare + stats.batchQualityShare, 1e-9)
    }

    @Test
    fun compareOrdersByCompositeAndTieById() {
        val high = host.evaluate("A", 300, 80.0, WeightScheme.BALANCED)
        val low = host.evaluate("B", 100, 60.0, WeightScheme.BALANCED)
        assertTrue(host.compare(high, low) > 0)
        // why：compare(high, high) 为同一对象，composite 与 itemId 均相等，比较恒等为 0（主件 compare 复合分相等再按 itemId 破并列）
        assertEquals(0, host.compare(high, high))
    }

    @Test
    fun pickAtReturnsRankOrNullOutOfRange() {
        val inputs = listOf(MoldpressInput("A", 300, 80.0), MoldpressInput("B", 100, 60.0))
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 10)
        assertEquals("A", aggregator.pickAt(stats, 1)?.itemId)
        assertTrue(aggregator.pickAt(stats, 99) == null)
    }

    @Test
    fun compositeSpreadAndThresholdFilter() {
        val inputs = listOf(MoldpressInput("A", 300, 80.0), MoldpressInput("B", 100, 60.0))
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 10)
        assertTrue(aggregator.compositeSpread(stats) > 0.0)
        assertEquals(1, aggregator.filterByCompositeThreshold(stats, 0.5).size)
        assertEquals(0, aggregator.filterByCompositeThreshold(stats, 0.99).size)
    }

    @Test
    fun fromNameFallsBackToBalanced() {
        assertEquals(WeightScheme.BALANCED, WeightScheme.fromName("均衡"))
        assertEquals(WeightScheme.BALANCED, WeightScheme.fromName("未知方案"))
    }

    @Test
    fun allInvalidBatchHasZeroValid() {
        val inputs = listOf(
            MoldpressInput("A", -5, 80.0),
            MoldpressInput("B", -2, 60.0)
        )
        val stats = aggregator.rank(host, inputs, WeightScheme.BALANCED, 10)
        assertEquals(2, stats.count)
        assertEquals(0, stats.validCount)
        assertEquals(0.0, stats.bestComposite, 1e-9)
    }
}
