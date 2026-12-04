package io.legado.app.core.a2.silk2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * silk2 三件（Weave / Fold / SilkStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：两向间距非正判 invalid；密度比落在 [0.85,1.15] 为等密，
 * 越界标 skewed；负幅 / 非正周期判 invalid 平展；折叠角超 180° 标 overlap 并截断；
 * 画像收口 skewed/overlap/invalid 计数、平均节距与褶皱条数。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Silk2Test {

    /** 正常：等密两向间距不标 skewed，节距等于间距。 */
    @Test
    fun balancedWeaveIsNotSkewed() {
        val result = Weave.mesh(2.0, 2.0)
        assertFalse(result.skewed)
        assertFalse(result.invalid)
        assertEquals(2.0, result.pitch, 1e-9)
        assertEquals(1.0, result.densityRatio, 1e-9)
    }

    /** 正常：节距取经、纬两向间距的均值。 */
    @Test
    fun pitchIsMeanOfTwoSpacings() {
        val result = Weave.mesh(2.0, 4.0)
        assertEquals(3.0, result.pitch, 1e-9)
    }

    /** 边界：密度比恰为下限 0.85，压阈归合法，不标 skewed。 */
    @Test
    fun ratioAtLowerBandEdgeIsBalanced() {
        val result = Weave.mesh(0.85, 1.0)
        assertFalse(result.skewed)
    }

    /** 边界：密度比恰为上限 1.15，压阈归合法，不标 skewed。 */
    @Test
    fun ratioAtUpperBandEdgeIsBalanced() {
        val result = Weave.mesh(1.15, 1.0)
        assertFalse(result.skewed)
    }

    /** 非法输入：间距为 0 判 invalid，节距记 0。 */
    @Test
    fun zeroSpacingIsInvalid() {
        val result = Weave.mesh(0.0, 2.0)
        assertTrue(result.invalid)
        assertEquals(0.0, result.pitch, 1e-9)
    }

    /** 非法输入：负间距判 invalid，密度比兜底 1.0。 */
    @Test
    fun negativeSpacingIsInvalid() {
        val result = Weave.mesh(-1.0, 2.0)
        assertTrue(result.invalid)
        assertEquals(1.0, result.densityRatio, 1e-9)
    }

    /** 正常：密度比 1.5 偏离等密带，标 skewed 留痕。 */
    @Test
    fun skewedRatioIsMarked() {
        val result = Weave.mesh(3.0, 2.0)
        assertTrue(result.skewed)
        assertFalse(result.invalid)
    }

    /** 正常：正弦起伏在四分之一周期处取满幅，零点起幅为 0。 */
    @Test
    fun foldSineReliefQuarterPeriodReachesAmplitude() {
        val fold = Fold.crease(amplitude = 2.0, period = 4.0, foldAngleDeg = 90.0)
        assertEquals(0.0, fold.reliefAt(0.0), 1e-9)
        assertEquals(2.0, fold.reliefAt(1.0), 1e-9)
        assertFalse(fold.invalid)
    }

    /** 非法输入：幅度为负判 invalid，幅度取 0，起伏恒平展。 */
    @Test
    fun negativeAmplitudeIsInvalidAndFlat() {
        val fold = Fold.crease(amplitude = -1.0, period = 4.0, foldAngleDeg = 90.0)
        assertTrue(fold.invalid)
        assertEquals(0.0, fold.amplitude, 1e-9)
        assertEquals(0.0, fold.reliefAt(1.0), 1e-9)
    }

    /** 边界：折叠角恰 180° 不算叠层，不标 overlap。 */
    @Test
    fun straightAngleIsNotOverlap() {
        val fold = Fold.crease(1.0, 4.0, Fold.MAX_ANGLE_DEG)
        assertFalse(fold.overlap)
        assertEquals(Fold.MAX_ANGLE_DEG, fold.foldedAngle, 1e-9)
    }

    /** 边界：折叠角 200° 标 overlap，并截到最大合法角 180°。 */
    @Test
    fun overAngleIsOverlapAndClipped() {
        val fold = Fold.crease(1.0, 4.0, 200.0)
        assertTrue(fold.overlap)
        assertEquals(Fold.MAX_ANGLE_DEG, fold.foldedAngle, 1e-9)
    }

    /** 非法输入：周期非正无法成波，判 invalid 平展兜底。 */
    @Test
    fun nonPositivePeriodIsInvalidAndFlat() {
        val fold = Fold.crease(1.0, 0.0, 90.0)
        assertTrue(fold.invalid)
        assertEquals(0.0, fold.reliefAt(2.0), 1e-9)
    }

    /** 正常：画像收口两路计数，平均节距只摊合法织纹件。 */
    @Test
    fun statsAggregateCountsAndAveragePitch() {
        val weaves = listOf(
            Weave.mesh(2.0, 2.0),
            Weave.mesh(3.0, 2.0),
            Weave.mesh(-1.0, 2.0),
        )
        val folds = listOf(
            Fold.crease(1.0, 4.0, 200.0),
            Fold.crease(-1.0, 4.0, 90.0),
        )
        val stats = SilkStatsBuilder.build(weaves, folds)
        assertEquals(3, stats.generationCount)
        assertEquals(1, stats.skewedCount)
        assertEquals(1, stats.overlapCount)
        assertEquals(2, stats.invalidCount)
        assertEquals(2.25, stats.averagePitch, 1e-9)
        assertEquals(2, stats.foldCount)
    }

    /** 边界：全非法织纹时平均节距记 0，不做除零。 */
    @Test
    fun allInvalidAveragePitchIsZero() {
        val weaves = listOf(Weave.mesh(-1.0, -2.0), Weave.mesh(0.0, 1.0))
        val stats = SilkStatsBuilder.build(weaves, emptyList())
        assertEquals(0.0, stats.averagePitch, 1e-9)
        assertEquals(2, stats.invalidCount)
    }

    /** 边界：空清单画像归零，与空基线一致。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        val stats = SilkStatsBuilder.build(emptyList(), emptyList())
        assertEquals(SilkStats.Empty, stats)
    }
}
