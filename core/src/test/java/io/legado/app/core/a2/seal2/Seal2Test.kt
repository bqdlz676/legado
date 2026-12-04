package io.legado.app.core.a2.seal2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * seal2 三件（Stamp / Wear / SealStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：尺寸 ≤0 判 invalid；浓度与压感钳 0..1；残缺比 = 1 − 压感，
 * 超 0.6 标 broken；负落印次数判 invalid 归 0；磨损超 0.8 标 worn；
 * 画像收口 broken/worn/invalid 计数、平均压感与平均磨损度。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Seal2Test {

    /** 正常：高压感落印残缺低，不标 broken。 */
    @Test
    fun highPressureStampIsNotBroken() {
        val stamp = Stamp.stamp(SealShape.SQUARE, size = 5.0, concentration = 0.8, pressure = 0.9)
        assertFalse(stamp.invalid)
        assertFalse(stamp.broken)
        assertEquals(0.1, stamp.defectRatio, 1e-9)
    }

    /** 正常：方 / 圆 / 椭圆三型均可落印。 */
    @Test
    fun threeShapesAreAllStampable() {
        for (shape in SealShape.entries) {
            val stamp = Stamp.stamp(shape, 5.0, 0.8, 0.8)
            assertEquals(shape, stamp.shape)
            assertFalse(stamp.invalid)
        }
    }

    /** 边界：残缺比恰为 0.6，压阈归合法，不标 broken。 */
    @Test
    fun defectAtThresholdIsNotBroken() {
        val stamp = Stamp.stamp(SealShape.CIRCLE, 5.0, 0.8, pressure = 0.4)
        assertEquals(0.6, stamp.defectRatio, 1e-9)
        assertFalse(stamp.broken)
    }

    /** 边界：压感 0.35 残缺 0.65 超阈值，标 broken 提示重盖。 */
    @Test
    fun lowPressureMarksBroken() {
        val stamp = Stamp.stamp(SealShape.OVAL, 5.0, 0.8, pressure = 0.35)
        assertTrue(stamp.broken)
        assertEquals(0.65, stamp.defectRatio, 1e-9)
    }

    /** 非法输入：尺寸为 0 或为负判 invalid，尺寸记 0。 */
    @Test
    fun nonPositiveSizeIsInvalid() {
        val zero = Stamp.stamp(SealShape.SQUARE, 0.0, 0.8, 0.8)
        val neg = Stamp.stamp(SealShape.SQUARE, -1.0, 0.8, 0.8)
        assertTrue(zero.invalid)
        assertTrue(neg.invalid)
        assertEquals(0.0, zero.size, 1e-9)
        assertEquals(0.0, neg.size, 1e-9)
    }

    /** 边界：朱砂浓度越界钳到 0..1。 */
    @Test
    fun concentrationOutOfRangeIsClamped() {
        val high = Stamp.stamp(SealShape.SQUARE, 5.0, 1.5, 0.8)
        val low = Stamp.stamp(SealShape.SQUARE, 5.0, -0.3, 0.8)
        assertEquals(1.0, high.concentration, 1e-9)
        assertEquals(0.0, low.concentration, 1e-9)
    }

    /** 正常：落印 50 次磨损度 0.5，未超 0.8，不标 worn。 */
    @Test
    fun lightWearIsNotWorn() {
        val wear = Wear.wear(50)
        assertFalse(wear.invalid)
        assertFalse(wear.worn)
        assertEquals(0.5, wear.wearLevel, 1e-9)
    }

    /** 边界：落印 90 次磨损度 0.9 超 0.8，标 worn。 */
    @Test
    fun heavyWearMarksWorn() {
        val wear = Wear.wear(90)
        assertTrue(wear.worn)
        assertEquals(0.9, wear.wearLevel, 1e-9)
    }

    /** 非法输入：落印次数为负判 invalid，次数归 0、崩口为空。 */
    @Test
    fun negativeImpressionsAreInvalid() {
        val wear = Wear.wear(-3)
        assertTrue(wear.invalid)
        assertEquals(0, wear.impressions)
        assertEquals(0.0, wear.wearLevel, 1e-9)
        assertTrue(wear.chips.isEmpty())
    }

    /** 正常：崩口点全部落在单位圆周边界上（x²+y²=1）。 */
    @Test
    fun chipsLieOnUnitCircle() {
        val wear = Wear.wear(80)
        assertTrue(wear.chips.isNotEmpty())
        for (chip in wear.chips) {
            assertEquals(1.0, chip.x * chip.x + chip.y * chip.y, 1e-9)
        }
    }

    /** 正常：同一份落印次数两次估算，崩口方位完全一致（确定性可回放）。 */
    @Test
    fun chipsAreDeterministic() {
        val first = Wear.wear(42).chips
        val second = Wear.wear(42).chips
        assertEquals(first.size, second.size)
        first.forEachIndexed { i, chip ->
            assertEquals(chip.x, second[i].x, 1e-12)
            assertEquals(chip.y, second[i].y, 1e-12)
        }
    }

    /** 正常：画像收口 broken/worn/invalid 计数，两路均值只摊合法件。 */
    @Test
    fun statsAggregateCountsAndAverages() {
        val stamps = listOf(
            Stamp.stamp(SealShape.SQUARE, 5.0, 0.8, 0.9),
            Stamp.stamp(SealShape.OVAL, 4.0, 0.7, 0.35),
            Stamp.stamp(SealShape.CIRCLE, 0.0, 0.5, 0.6),
        )
        val wears = listOf(
            Wear.wear(50),
            Wear.wear(90),
            Wear.wear(-2),
        )
        val stats = SealStatsBuilder.build(stamps, wears)
        assertEquals(3, stats.stampCount)
        assertEquals(1, stats.brokenCount)
        assertEquals(1, stats.wornCount)
        assertEquals(2, stats.invalidCount)
        assertEquals(0.625, stats.averagePressure, 1e-9)
        assertEquals(0.7, stats.averageWearLevel, 1e-9)
    }

    /** 边界：全非法件时两路均值记 0，不做除零。 */
    @Test
    fun allInvalidAveragesAreZero() {
        val stamps = listOf(Stamp.stamp(SealShape.SQUARE, -1.0, 0.5, 0.2))
        val wears = listOf(Wear.wear(-1))
        val stats = SealStatsBuilder.build(stamps, wears)
        assertEquals(0.0, stats.averagePressure, 1e-9)
        assertEquals(0.0, stats.averageWearLevel, 1e-9)
    }

    /** 边界：空清单画像归零，与空基线一致。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        assertEquals(SealStats.Empty, SealStatsBuilder.build(emptyList(), emptyList()))
    }
}
