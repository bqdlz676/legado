package io.legado.app.core.a2.lodb2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lodb2 三件（Select / Fade / LodStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：阈值 ≤0 判 invalid 兜底 1px；层级越界钳到 [0,maxLevel] 标
 * clamped；权重和不为 1 标 renormalized 按比例归一；两层同号标 overlap；平均层级与
 * 分布只统计选择上报，不把跨层权重对计入。
 */
class Lodb2Test {

    /** 正常：期望层级在范围内，原样选定，不钳制。 */
    @Test
    fun levelInRangeKeptAsIs() {
        val choice = LevelSelector.select(3, 8, 2.0)
        assertEquals(3, choice.level)
        assertFalse(choice.clamped)
        assertFalse(choice.invalid)
        assertEquals(2.0, choice.thresholdPx, 1e-9)
    }

    /** 越界：期望层级高于上限，钳到上限并标 clamped。 */
    @Test
    fun levelAboveMaxIsClamped() {
        val choice = LevelSelector.select(12, 8, 2.0)
        assertEquals(8, choice.level)
        assertTrue(choice.clamped)
        assertFalse(choice.invalid)
    }

    /** 越界：期望层级为负，钳到 0 并标 clamped。 */
    @Test
    fun negativeLevelIsClampedToZero() {
        val choice = LevelSelector.select(-2, 8, 2.0)
        assertEquals(0, choice.level)
        assertTrue(choice.clamped)
    }

    /** 非法：阈值 0 判 invalid，兜底取默认 1px。 */
    @Test
    fun zeroThresholdIsInvalidDefaultOnePx() {
        val choice = LevelSelector.select(3, 8, 0.0)
        assertTrue(choice.invalid)
        assertEquals(LevelSelector.DEFAULT_THRESHOLD, choice.thresholdPx, 1e-9)
    }

    /** 非法：负阈值同样判 invalid 兜底。 */
    @Test
    fun negativeThresholdIsInvalid() {
        val choice = LevelSelector.select(3, 8, -0.5)
        assertTrue(choice.invalid)
        assertEquals(1.0, choice.thresholdPx, 1e-9)
    }

    /** 非法：最大层级 <0 判 invalid，层级落 0。 */
    @Test
    fun negativeMaxLevelIsInvalid() {
        val choice = LevelSelector.select(3, -1, 2.0)
        assertTrue(choice.invalid)
        assertEquals(0, choice.level)
    }

    /** 正常：t=0 全低层，t=1 全高层。 */
    @Test
    fun fadeEndpointsFullyOnOneLayer() {
        val low = CrossFade.byT(2, 3, 0.0)
        assertEquals(1.0, low.weightLow, 1e-9)
        assertEquals(0.0, low.weightHigh, 1e-9)
        val high = CrossFade.byT(2, 3, 1.0)
        assertEquals(0.0, high.weightLow, 1e-9)
        assertEquals(1.0, high.weightHigh, 1e-9)
    }

    /** 边界：t=0.5 两层对半；t 越界钳到 [0,1]。 */
    @Test
    fun fadeHalfAndOutOfRangeClamped() {
        val half = CrossFade.byT(2, 3, 0.5)
        assertEquals(0.5, half.weightLow, 1e-9)
        assertEquals(0.5, half.weightHigh, 1e-9)
        val over = CrossFade.byT(2, 3, 2.0)
        assertEquals(0.0, over.weightLow, 1e-9)
        assertEquals(1.0, over.weightHigh, 1e-9)
    }

    /** 正常：权重和为 1，不标 renormalized。 */
    @Test
    fun unitWeightsNeedNoRenormalize() {
        val pair = CrossFade.byWeights(2, 3, 0.3, 0.7)
        assertFalse(pair.renormalized)
        assertEquals(0.3, pair.weightLow, 1e-9)
        assertEquals(0.7, pair.weightHigh, 1e-9)
    }

    /** 越界：权重和不为 1，标 renormalized 并按比例归一。 */
    @Test
    fun unequalWeightsAreRenormalized() {
        val pair = CrossFade.byWeights(2, 3, 1.0, 1.0)
        assertTrue(pair.renormalized)
        assertEquals(0.5, pair.weightLow, 1e-9)
        assertEquals(0.5, pair.weightHigh, 1e-9)
    }

    /** 边界：权重和接近 0，对半兜底，不除零出 NaN。 */
    @Test
    fun nearZeroWeightsFallBackToHalf() {
        val pair = CrossFade.byWeights(2, 3, 0.0, 0.0)
        assertTrue(pair.renormalized)
        assertEquals(0.5, pair.weightLow, 1e-9)
        assertEquals(0.5, pair.weightHigh, 1e-9)
        assertFalse(pair.weightLow.isNaN())
    }

    /** 边界：两层同号标 overlap，留在重叠区。 */
    @Test
    fun sameLayerMarksOverlap() {
        val pair = CrossFade.byT(4, 4, 0.5)
        assertTrue(pair.overlap)
        val weighted = CrossFade.byWeights(4, 4, 0.5, 0.5)
        assertTrue(weighted.overlap)
    }

    /** 正常：画像累计 clamped / renormalized / overlap / invalid，平均层级与分布正确。 */
    @Test
    fun statsAccumulatesMarksAndDistribution() {
        val recorder = LodStatsRecorder()
        recorder.recordChoice(LevelSelector.select(3, 8, 2.0))
        recorder.recordChoice(LevelSelector.select(12, 8, 2.0))
        recorder.recordChoice(LevelSelector.select(1, 8, 0.0))
        recorder.recordFade(CrossFade.byWeights(2, 3, 1.0, 1.0))
        recorder.recordFade(CrossFade.byT(4, 4, 0.5))
        val stats = recorder.snapshot()
        assertEquals(3, stats.selectCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.renormalizedCount)
        assertEquals(1, stats.overlapCount)
        assertEquals((3 + 8 + 1) / 3.0, stats.avgLevel, 1e-9)
        assertEquals(1, stats.distribution[3])
        assertEquals(1, stats.distribution[8])
        assertEquals(1, stats.distribution[1])
    }

    /** 边界：空基线计数归零、平均层级 0、分布空表。 */
    @Test
    fun emptyBaselineIsAllZero() {
        val empty = LodStats.Empty
        assertEquals(0L, empty.selectCount)
        assertEquals(0.0, empty.avgLevel, 1e-9)
        assertTrue(empty.distribution.isEmpty())
    }
}
