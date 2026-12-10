package io.legado.app.core.a2.rubbing2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rubbing2 三件（Ink / Stone / RubbingStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：压印次数 <0 判 invalid 归 0；明度跌破 0.08 标 overInked
 * 并钳到最小明度；石花阈值越界钳 0..1 标 clamped；字口崩缺 >0.5 标 eroded；
 * 画像收口 overInked/eroded/clamped/invalid 计数、平均明度与平均字口完整度。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Rubbing2Test {

    /** 正常：湿拓三压明度 0.82，未过墨、未非法。 */
    @Test
    fun wetNormalInkIsNotOverInked() {
        val ink = Ink.apply(InkType.WET, 3)
        assertFalse(ink.invalid)
        assertFalse(ink.overInked)
        assertEquals(0.82, ink.lightness, 1e-9)
    }

    /** 正常：干拓五压明度 0.80，损耗慢于湿拓。 */
    @Test
    fun dryNormalInkLosesLightnessSlower() {
        val ink = Ink.apply(InkType.DRY, 5)
        assertFalse(ink.invalid)
        assertEquals(0.80, ink.lightness, 1e-9)
    }

    /** 边界：干拓 23 压明度恰为 0.08，压阈归合法，不标 overInked。 */
    @Test
    fun lightnessAtFloorIsNotOverInked() {
        val ink = Ink.apply(InkType.DRY, 23)
        assertFalse(ink.overInked)
        assertEquals(0.08, ink.lightness, 1e-9)
    }

    /** 边界：干拓 24 压明度跌破 0.08，标 overInked 并钳到最小明度。 */
    @Test
    fun belowFloorMarksOverInkedAndClamps() {
        val ink = Ink.apply(InkType.DRY, 24)
        assertTrue(ink.overInked)
        assertEquals(0.08, ink.lightness, 1e-9)
    }

    /** 非法输入：压印次数为负判 invalid，次数归 0。 */
    @Test
    fun negativeImpressionsAreInvalid() {
        val ink = Ink.apply(InkType.WET, -3)
        assertTrue(ink.invalid)
        assertEquals(0, ink.impressions)
        assertFalse(ink.overInked)
    }

    /** 正常：阈值 0.5 生成 6 块石花，未越界不标 clamped。 */
    @Test
    fun inRangeThresholdIsNotClamped() {
        val stone = Stone.examine(0.5, 0.2)
        assertFalse(stone.clamped)
        assertEquals(6, stone.flowerCount)
    }

    /** 边界：阈值 1.5 越上界，钳到 1.0 并标 clamped，斑块取满上限。 */
    @Test
    fun thresholdAboveOneIsClamped() {
        val stone = Stone.examine(1.5, 0.2)
        assertTrue(stone.clamped)
        assertEquals(1.0, stone.threshold, 1e-9)
        assertEquals(12, stone.flowerCount)
    }

    /** 边界：阈值 −0.2 越下界，钳到 0.0 并标 clamped，无斑块。 */
    @Test
    fun thresholdBelowZeroIsClamped() {
        val stone = Stone.examine(-0.2, 0.2)
        assertTrue(stone.clamped)
        assertEquals(0.0, stone.threshold, 1e-9)
        assertEquals(0, stone.flowerCount)
    }

    /** 边界：崩缺比恰为 0.5，压阈归合法，不标 eroded。 */
    @Test
    fun erosionAtThresholdIsNotEroded() {
        val stone = Stone.examine(0.5, 0.5)
        assertFalse(stone.eroded)
    }

    /** 非法品相：崩缺比 0.6 超阈值，标 eroded 提示换拓本。 */
    @Test
    fun highErosionMarksEroded() {
        val stone = Stone.examine(0.5, 0.6)
        assertTrue(stone.eroded)
        assertEquals(0.6, stone.erosionRatio, 1e-9)
    }

    /** 正常：同一阈值两次检视斑块数一致（确定性可回放）。 */
    @Test
    fun flowerCountIsDeterministic() {
        val first = Stone.examine(0.7, 0.3).flowerCount
        val second = Stone.examine(0.7, 0.3).flowerCount
        assertEquals(first, second)
    }

    /** 正常：画像收口四路计数，两路均值只摊合法件。 */
    @Test
    fun statsAggregateCountsAndAverages() {
        val inks = listOf(
            Ink.apply(InkType.WET, 3),
            Ink.apply(InkType.DRY, 24),
            Ink.apply(InkType.WET, -1),
        )
        val stones = listOf(
            Stone.examine(0.5, 0.4),
            Stone.examine(1.5, 0.6),
        )
        val stats = RubbingStatsBuilder.build(inks, stones)
        assertEquals(3, stats.impressionCount)
        assertEquals(1, stats.overInkedCount)
        assertEquals(1, stats.erodedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(0.45, stats.averageLightness, 1e-9)
        assertEquals(0.5, stats.averageEdgeIntegrity, 1e-9)
    }

    /** 边界：全非法墨色件时平均明度记 0，不做除零。 */
    @Test
    fun allInvalidLightnessAverageIsZero() {
        val inks = listOf(Ink.apply(InkType.WET, -2))
        val stats = RubbingStatsBuilder.build(inks, emptyList())
        assertEquals(0.0, stats.averageLightness, 1e-9)
        assertEquals(0.0, stats.averageEdgeIntegrity, 1e-9)
    }

    /** 边界：空清单画像归零，与空基线一致。 */
    @Test
    fun emptyStatsBaselineIsAllZero() {
        assertEquals(RubbingStats.Empty, RubbingStatsBuilder.build(emptyList(), emptyList()))
    }
}
