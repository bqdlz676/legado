package io.legado.app.core.a2.scrollroll2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * scrollroll2 三件（Roll / Axis / RollStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：卷起超总长标 overRolled 并钳到全长；半径 ≤0 判 invalid
 * 取最小 1；方向非法判 invalid 回退 UP；卷起比例越界钳 0..1 标 clamped；
 * 画像收口 overRolled/clamped/invalid 计数与平均可见比例。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Scrollroll2Test {

    /** 正常：卷起四成，可见长为总长六成。 */
    @Test
    fun rollHalfLeavesExpectedVisible() {
        val roll = Roll.roll(totalLength = 10.0, rolledLength = 4.0, axisRadius = 2.0)
        assertEquals(6.0, roll.visibleLength, 1e-9)
        assertFalse(roll.overRolled)
        assertFalse(roll.invalid)
    }

    /** 边界：卷到全长，可见长为 0。 */
    @Test
    fun rolledToFullLeavesZeroVisible() {
        val roll = Roll.roll(10.0, 10.0, 2.0)
        assertEquals(0.0, roll.visibleLength, 1e-9)
        assertEquals(10.0, roll.rolledLength, 1e-9)
    }

    /** 边界：卷起 0，可见长等于全长。 */
    @Test
    fun zeroRolledLeavesFullVisible() {
        val roll = Roll.roll(10.0, 0.0, 2.0)
        assertEquals(10.0, roll.visibleLength, 1e-9)
    }

    /** 边界：卷起超总长标 overRolled，钳到全长、可见为 0。 */
    @Test
    fun overRolledIsMarkedAndClipped() {
        val roll = Roll.roll(10.0, 12.0, 2.0)
        assertTrue(roll.overRolled)
        assertEquals(10.0, roll.rolledLength, 1e-9)
        assertEquals(0.0, roll.visibleLength, 1e-9)
    }

    /** 非法输入：半径为 0 或为负判 invalid，半径取最小 1。 */
    @Test
    fun nonPositiveRadiusIsInvalidAndFallbackToOne() {
        val zero = Roll.roll(10.0, 2.0, 0.0)
        val neg = Roll.roll(10.0, 2.0, -1.0)
        assertTrue(zero.invalid)
        assertTrue(neg.invalid)
        assertEquals(Roll.MIN_RADIUS, zero.axisRadius, 1e-9)
        assertEquals(Roll.MIN_RADIUS, neg.axisRadius, 1e-9)
    }

    /** 正常：英文 up/top 与中文「上」均解析为 UP。 */
    @Test
    fun upwardDirectionsParseToUp() {
        assertEquals(AxisDirection.UP, Axis.resolve("up", 0.5).direction)
        assertEquals(AxisDirection.UP, Axis.resolve("top", 0.5).direction)
        assertEquals(AxisDirection.UP, Axis.resolve("上", 0.5).direction)
    }

    /** 正常：下 / 左 / 右三向分别解析到对应方向。 */
    @Test
    fun otherDirectionsParseCorrectly() {
        assertEquals(AxisDirection.DOWN, Axis.resolve("下", 0.5).direction)
        assertEquals(AxisDirection.LEFT, Axis.resolve("左", 0.5).direction)
        assertEquals(AxisDirection.RIGHT, Axis.resolve("right", 0.5).direction)
    }

    /** 非法输入：方向称呼无法识别判 invalid，回退 UP 兜底。 */
    @Test
    fun unknownDirectionIsInvalidAndFallsBackToUp() {
        val axis = Axis.resolve("斜向", 0.5)
        assertTrue(axis.invalid)
        assertEquals(AxisDirection.UP, axis.direction)
    }

    /** 边界：比例恰为 0 与 1，不标 clamped。 */
    @Test
    fun ratioBoundariesAreNotClamped() {
        assertFalse(Axis.resolve("up", 0.0).clamped)
        assertFalse(Axis.resolve("up", 1.0).clamped)
    }

    /** 边界：比例为负钳到 0，超 1 钳到 1，均标 clamped。 */
    @Test
    fun ratioOutOfRangeIsClamped() {
        val low = Axis.resolve("up", -0.2)
        val high = Axis.resolve("up", 1.5)
        assertTrue(low.clamped)
        assertTrue(high.clamped)
        assertEquals(0.0, low.ratio, 1e-9)
        assertEquals(1.0, high.ratio, 1e-9)
    }

    /** 正常：画像收口 overRolled/clamped/invalid 计数与平均可见比例。 */
    @Test
    fun statsAggregateCountsAndAverageRatio() {
        val rolls = listOf(
            Roll.roll(10.0, 4.0, 2.0),
            Roll.roll(10.0, 12.0, 2.0),
            Roll.roll(10.0, 5.0, -1.0),
        )
        val axes = listOf(
            Axis.resolve("左", 0.5),
            Axis.resolve("斜", 1.5),
        )
        val stats = RollStatsBuilder.build(rolls, axes)
        assertEquals(3, stats.rollCount)
        assertEquals(1, stats.overRolledCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(2, stats.invalidCount)
        assertEquals((0.6 + 0.0 + 0.5) / 3.0, stats.averageVisibleRatio, 1e-9)
    }

    /** 边界：总长为 0 的卷可见比例记 0，不做除零。 */
    @Test
    fun zeroTotalNoDivideByZero() {
        val roll = Roll.roll(0.0, 0.0, 2.0)
        val stats = RollStatsBuilder.build(listOf(roll), emptyList())
        assertEquals(0.0, stats.averageVisibleRatio, 1e-9)
    }

    /** 边界：空清单画像归零，与空基线一致。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        assertEquals(RollStats.Empty, RollStatsBuilder.build(emptyList(), emptyList()))
    }
}
