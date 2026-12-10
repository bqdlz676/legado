package io.legado.app.core.a2.bleed2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bleed2 三包件（Spread / Stack / BleedStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：栅格圆膨胀遇边界截断；半径 ≤0 判 invalid；越界像素
 * 单独记账；合成 alpha 越界钳制、全透明跳过；统计快照逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Bleed2Test {

    /** 正常：大图层中心扩散，覆盖为正，不截断不越界。 */
    @Test
    fun diffuseInsideLayerNoClip() {
        val result = Spread.diffuse(width = 20, height = 20, cx = 10, cy = 10, radius = 2.0)
        assertFalse(result.invalid)
        assertFalse(result.clipped)
        assertFalse(result.outOfBounds)
        assertTrue(result.covered > 0)
        assertEquals(0, result.outOfBoundsPixels)
    }

    /** 边界：源点贴图层角，圆被边界截断并产生越界像素。 */
    @Test
    fun diffuseAtEdgeClippedOutOfBounds() {
        val result = Spread.diffuse(width = 10, height = 10, cx = 0, cy = 0, radius = 3.0)
        assertTrue(result.clipped)
        assertTrue(result.outOfBounds)
        assertTrue(result.outOfBoundsPixels > 0)
        assertTrue(result.covered > 0)
    }

    /** 非法：半径为 0 或负均判 invalid，覆盖归零。 */
    @Test
    fun nonPositiveRadiusInvalid() {
        val zero = Spread.diffuse(width = 10, height = 10, cx = 5, cy = 5, radius = 0.0)
        val negative = Spread.diffuse(width = 10, height = 10, cx = 5, cy = 5, radius = -2.0)
        assertTrue(zero.invalid)
        assertTrue(negative.invalid)
        assertEquals(0, zero.covered)
    }

    /** 非法：半径非有限值判 invalid，不抛异常。 */
    @Test
    fun nanRadiusInvalid() {
        val result = Spread.diffuse(width = 10, height = 10, cx = 5, cy = 5, radius = Double.NaN)
        assertTrue(result.invalid)
        assertEquals(0, result.covered)
    }

    /** 非法：图层宽或高 ≤0 判 invalid。 */
    @Test
    fun invalidLayerDimensions() {
        val zeroWidth = Spread.diffuse(width = 0, height = 10, cx = 0, cy = 0, radius = 2.0)
        val negativeHeight = Spread.diffuse(width = 10, height = -3, cx = 0, cy = 0, radius = 2.0)
        assertTrue(zeroWidth.invalid)
        assertTrue(negativeHeight.invalid)
    }

    /** 正常：两层按 over 顺序合成，参与层数为 2。 */
    @Test
    fun composeTwoLayersApplied() {
        val layers = listOf(BleedLayer(alpha = 0.5, weight = 1.0), BleedLayer(alpha = 0.5, weight = 0.0))
        val result = Stack.compose(layers)
        assertEquals(2, result.layersApplied)
        assertEquals(0, result.transparent)
        assertEquals(0, result.clamped)
        assertEquals(0.25, result.blended, 1e-9)
    }

    /** 边界：alpha 越上界钳到 1.0，标 clamped。 */
    @Test
    fun alphaAboveOneClamped() {
        val result = Stack.compose(listOf(BleedLayer(alpha = 1.5, weight = 0.8)))
        assertEquals(1, result.clamped)
        assertEquals(1, result.layersApplied)
    }

    /** 边界：全透明层跳过，标 transparent，不进合成。 */
    @Test
    fun transparentLayerSkipped() {
        val result = Stack.compose(listOf(BleedLayer(alpha = 0.0, weight = 0.6)))
        assertEquals(1, result.transparent)
        assertEquals(0, result.layersApplied)
        assertEquals(0.0, result.blended, 0.0)
    }

    /** 边界：非有限 alpha 兜底为全透明，同时计入 clamped 留痕。 */
    @Test
    fun nanAlphaFallbackTransparentClamped() {
        val result = Stack.compose(listOf(BleedLayer(alpha = Double.NaN, weight = 0.4)))
        assertEquals(1, result.clamped)
        assertEquals(1, result.transparent)
    }

    /** 统计：扩散截断/越界/非法计数与平均覆盖面积逐项对账。 */
    @Test
    fun spreadRecorderAggregatesCoverage() {
        val recorder = BleedStatsRecorder()
        val center = Spread.diffuse(width = 20, height = 20, cx = 10, cy = 10, radius = 2.0)
        val edge = Spread.diffuse(width = 10, height = 10, cx = 0, cy = 0, radius = 3.0)
        val bad = Spread.diffuse(width = 0, height = 0, cx = 0, cy = 0, radius = 1.0)
        recorder.record(center)
        recorder.record(edge)
        recorder.record(bad)

        val stats = recorder.snapshot()
        assertEquals(3, stats.spreadCount)
        assertEquals(1, stats.clipped)
        assertEquals(1, stats.outOfBounds)
        assertEquals(1, stats.invalid)
        val expectedAvg = (center.covered + edge.covered + 0) / 3.0
        assertEquals(expectedAvg, stats.averageCoverage, 1e-9)
    }

    /** 统计：合成侧 clamped 与 transparent 层数入账，不与扩散计数混淆。 */
    @Test
    fun stackRecorderAggregatesClampedTransparent() {
        val recorder = BleedStatsRecorder()
        recorder.record(Stack.compose(listOf(BleedLayer(alpha = 1.5, weight = 0.8))))
        recorder.record(Stack.compose(listOf(BleedLayer(alpha = 0.0, weight = 0.6))))
        val stats = recorder.snapshot()
        assertEquals(1, stats.clamped)
        assertEquals(1, stats.transparent)
        assertEquals(0, stats.invalid)
    }

    /** 统计：无任何记录时空基线逐项归零，平均覆盖不除零。 */
    @Test
    fun emptyBleedStatsAllZero() {
        val stats = BleedStatsRecorder().snapshot()
        assertEquals(BleedStats.Empty, stats)
        assertEquals(0.0, stats.averageCoverage, 0.0)
    }
}
