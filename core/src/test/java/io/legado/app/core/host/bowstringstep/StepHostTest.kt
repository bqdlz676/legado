package io.legado.app.core.host.bowstringstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * step 包测试：五阶正常归属、边界等值归属、非法入参、幂等、空态、分布统计。
 */
class StepHostTest {

    private val host = StepHost()
    private val stats = StepStats()

    /** 近阶：10 米落近 */
    @Test
    fun range_near_classifiesNear() {
        assertEquals(StepTier.NEAR, host.classify(10.0).tier)
    }

    /** 中阶：45 米落中 */
    @Test
    fun range_mid_classifiesMid() {
        assertEquals(StepTier.MID, host.classify(45.0).tier)
    }

    /** 远阶：75 米落远 */
    @Test
    fun range_far_classifiesFar() {
        assertEquals(StepTier.FAR, host.classify(75.0).tier)
    }

    /** 极阶：105 米落极 */
    @Test
    fun range_extreme_classifiesExtreme() {
        assertEquals(StepTier.EXTREME, host.classify(105.0).tier)
    }

    /** 超阶：150 米落超 */
    @Test
    fun range_super_classifiesSuper() {
        assertEquals(StepTier.SUPER, host.classify(150.0).tier)
    }

    /** 等值归属：恰 30 米归上一阶中，不留近阶 */
    @Test
    fun boundary_at30_belongsToMid() {
        val result = host.classify(30.0)
        assertEquals(StepTier.MID, result.tier)
        assertTrue(result.boundaryHit)
    }

    /** 等值归属：恰 60 米归远阶 */
    @Test
    fun boundary_at60_belongsToFar() {
        assertEquals(StepTier.FAR, host.classify(60.0).tier)
    }

    /** 等值归属：恰 90 米归极阶 */
    @Test
    fun boundary_at90_belongsToExtreme() {
        assertEquals(StepTier.EXTREME, host.classify(90.0).tier)
    }

    /** 等值归属：恰 120 米归超阶 */
    @Test
    fun boundary_at120_belongsToSuper() {
        assertEquals(StepTier.SUPER, host.classify(120.0).tier)
    }

    /** 零射程：合法下界，落近阶 */
    @Test
    fun range_zero_classifiesNear() {
        assertEquals(StepTier.NEAR, host.classify(0.0).tier)
    }

    /** 负射程：测距失真，落无效阶 */
    @Test
    fun range_negative_classifiesInvalid() {
        assertEquals(StepTier.INVALID, host.classify(-5.0).tier)
    }

    /** NaN 射程：落无效阶，不崩 */
    @Test
    fun range_nan_classifiesInvalid() {
        assertEquals(StepTier.INVALID, host.classify(Double.NaN).tier)
    }

    /** 无穷射程：落无效阶 */
    @Test
    fun range_infinite_classifiesInvalid() {
        assertEquals(StepTier.INVALID, host.classify(Double.POSITIVE_INFINITY).tier)
    }

    /** 边界标记：30.0 命中边界，31.0 不命中 */
    @Test
    fun isBoundary_marksOnlyExactBoundaries() {
        assertTrue(host.isBoundary(30.0))
        assertFalse(host.isBoundary(31.0))
    }

    /** 幂等：同一射程连判两次，结果相等 */
    @Test
    fun classify_isIdempotent() {
        assertEquals(host.classify(45.0), host.classify(45.0))
    }

    /** 空台账：批量为空，汇总分布五阶齐备且全零 */
    @Test
    fun batch_empty_summarizesZeroDistribution() {
        val results = host.classifyBatch(emptyList())
        assertTrue(results.isEmpty())
        val summary = stats.summarize(results)
        assertEquals(0, summary.validCount)
        assertEquals(0, summary.invalidCount)
        assertEquals(0, summary.distribution.values.sum())
    }

    /** 分布统计：各阶计数与落阶一致，榜首阶取最多者 */
    @Test
    fun summarize_countsPerTierAndPicksTop() {
        val results = host.classifyBatch(listOf(10.0, 20.0, 45.0, 75.0, 150.0))
        val summary = stats.summarize(results)
        assertEquals(2, summary.distribution[StepTier.NEAR])
        assertEquals(1, summary.distribution[StepTier.MID])
        assertEquals(StepTier.NEAR, summary.topTier)
    }

    /** 覆盖率：五阶各一条时铺满，记 1.0 */
    @Test
    fun coverage_fullWhenAllTiersAppear() {
        val results = host.classifyBatch(listOf(10.0, 45.0, 75.0, 105.0, 150.0))
        assertEquals(1.0, stats.coverage(results), 1e-9)
    }

    @Test
    fun crossesBoundaryDetectsTierChangeAndInvalidPair() {
        assertTrue(host.crossesBoundary(10.0, 45.0))
        assertFalse(host.crossesBoundary(10.0, 10.0))
        assertFalse(host.crossesBoundary(10.0, Double.NaN))
    }

    @Test
    fun transitionCountCountsAdjacentTierSwaps() {
        val results = host.classifyBatch(listOf(10.0, 45.0, 10.0))
        assertEquals(2, host.transitionCount(results))
    }

    @Test
    fun tierIndexOrdersFiveTiersAndInvalid() {
        assertEquals(0, host.tierIndex(StepTier.NEAR))
        assertEquals(4, host.tierIndex(StepTier.SUPER))
        assertEquals(-1, host.tierIndex(StepTier.INVALID))
    }

    @Test
    fun inTierMatchesTierMembership() {
        assertTrue(host.inTier(45.0, StepTier.MID))
        assertFalse(host.inTier(45.0, StepTier.NEAR))
    }

    @Test
    fun validAverageRangeSkipsInvalid() {
        val results = host.classifyBatch(listOf(10.0, 45.0, -5.0))
        assertEquals(27.5, host.validAverageRange(results), 1e-9)
    }

    @Test
    fun overallAverageDoesNotPoisonByNonFinite() {
        val results = host.classifyBatch(listOf(10.0, 20.0, Double.NaN))
        val average = stats.overallAverage(results)
        assertFalse(average.isNaN())
        assertFalse(average.isInfinite())
        assertEquals(10.0, average, 1e-9)
    }

    @Test
    fun longestShotPicksMaxValidRange() {
        val results = host.classifyBatch(listOf(10.0, 45.0, 150.0))
        assertEquals(150.0, host.longestShot(results)!!.rangeM, 1e-9)
    }

    @Test
    fun countAboveThresholdKeepsValidFarShots() {
        val results = host.classifyBatch(listOf(10.0, 45.0, 75.0, 150.0))
        assertEquals(2, stats.countAbove(results, 70.0))
    }

    @Test
    fun boundaryRatioOverValidEntries() {
        val results = host.classifyBatch(listOf(30.0, 45.0))
        assertEquals(0.5, stats.boundaryRatio(results), 1e-9)
    }

    @Test
    fun `boundary and interval exports settle counts`() {
        assertEquals(4, host.boundaryCount())
        assertEquals(4, host.boundaries().size)
        assertEquals(5, host.intervals().size)
        assertEquals(5, host.validTiers().size)
    }

    @Test
    fun `nearest boundary distance and describe text`() {
        val nearest = host.nearestBoundary(45.0)
        assertEquals(30.0, nearest!!.upperBoundM, 1e-9)
        assertEquals(15.0, host.distanceToNearestBoundary(45.0), 1e-9)
        assertTrue(host.describe(host.classify(45.0)).contains("中"))
    }
}
