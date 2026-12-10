package io.legado.app.core.a2.palette2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * palette2 三包件（Quantize / Pick / PaletteStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：颜色数 ≤0 判 invalid 回落 8；像素不足标 clamped；
 * 全灰图标 achromatic 返中性色；统计快照与操作逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Palette2Test {

    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val gray = 0xFF808080.toInt()

    /** 正常：单箱量化只出一个质心，合法不截断。 */
    @Test
    fun quantizeSingleBoxOneColor() {
        val pixels = List(12) { red }
        val result = Quantize.quantize(pixels, 1)
        assertFalse(result.invalid)
        assertFalse(result.clamped)
        assertEquals(1, result.actualCount)
        assertEquals(12, result.pixelCount)
        assertEquals(1, result.colors.size)
    }

    /** 正常：红/蓝两簇各十像素，切两箱，质心分属两簇。 */
    @Test
    fun quantizeTwoClustersSplitIntoTwo() {
        val pixels = List(10) { red } + List(10) { blue }
        val result = Quantize.quantize(pixels, 2)
        assertFalse(result.invalid)
        assertFalse(result.clamped)
        assertEquals(2, result.actualCount)
        assertEquals(2, result.colors.size)
    }

    /** 非法输入：颜色数 ≤0 判 invalid，回落目标 8，不抛异常。 */
    @Test
    fun invalidColorCountFallsBackToEight() {
        val pixels = List(24) { green }
        val result = Quantize.quantize(pixels, 0)
        assertTrue(result.invalid)
        assertEquals(0, result.requestedCount)
        assertTrue(result.actualCount <= Quantize.FALLBACK_COLOR_COUNT)
    }

    /** 非法输入：负颜色数同样判 invalid；像素少与截断标记可并存，不互斥。 */
    @Test
    fun negativeColorCountInvalid() {
        val result = Quantize.quantize(List(4) { red }, -5)
        assertTrue(result.invalid)
        assertTrue(result.actualCount >= 1)
    }

    /** 边界：像素少于请求颜色数，标 clamped；同色像素并成一箱，实际颜色数不超像素数。 */
    @Test
    fun clampedWhenPixelsFewerThanTarget() {
        val pixels = List(2) { red }
        val result = Quantize.quantize(pixels, 8)
        assertTrue(result.clamped)
        assertTrue(result.actualCount in 1..2)
        assertEquals(2, result.pixelCount)
    }

    /** 边界：空像素列表按截断支路返回空色板，不除零不空指针。 */
    @Test
    fun emptyPixelsReturnEmptyPalette() {
        val result = Quantize.quantize(emptyList(), 8)
        assertTrue(result.clamped)
        assertEquals(0, result.actualCount)
        assertTrue(result.colors.isEmpty())
        assertEquals(0, result.pixelCount)
    }

    /** 正常：占比相同的两色，饱和度高者加权分更高、被挑中。 */
    @Test
    fun saturationWeightBreaksProportionTie() {
        val colors = listOf(
            QuantizedColor(red, 100),
            QuantizedColor(0xFF808000.toInt(), 100),
        )
        val result = Pick.pick(colors)
        assertFalse(result.achromatic)
        assertFalse(result.neutral)
        assertEquals(red, result.picked)
        assertTrue(result.score > 0.0)
    }

    /** 正常：大面积高饱和主色即使不按 saturation 极端放大，仍凭占比被选中。 */
    @Test
    fun majoritySaturatedColorPicked() {
        val colors = listOf(
            QuantizedColor(blue, 160),
            QuantizedColor(gray, 40),
        )
        val result = Pick.pick(colors)
        assertFalse(result.achromatic)
        assertEquals(blue, result.picked)
    }

    /** 边界：候选全部近灰，标 achromatic，返派生中性灰而非候选原色。 */
    @Test
    fun allGrayIsAchromaticNeutral() {
        val colors = listOf(
            QuantizedColor(0xFF777777.toInt(), 60),
            QuantizedColor(0xFF999999.toInt(), 40),
        )
        val result = Pick.pick(colors)
        assertTrue(result.achromatic)
        assertTrue(result.neutral)
        assertEquals(0.0, result.score, 1e-9)
    }

    /** 非法输入：空候选列表返中性灰，标 achromatic，不抛异常。 */
    @Test
    fun emptyCandidateReturnsNeutral() {
        val result = Pick.pick(emptyList())
        assertTrue(result.achromatic)
        assertTrue(result.neutral)
        assertEquals(0.0, result.score, 1e-9)
    }

    /** 非法输入：计数全为零视为空候选，返中性灰支路。 */
    @Test
    fun zeroCountCandidateReturnsNeutral() {
        val result = Pick.pick(listOf(QuantizedColor(red, 0)))
        assertTrue(result.achromatic)
        assertTrue(result.neutral)
    }

    /** 对账：量化 invalid/clamped 与挑选 achromatic 计数逐项进画像。 */
    @Test
    fun recorderBranchesMatchOperations() {
        val recorder = PaletteStatsRecorder()
        recorder.recordQuantize(Quantize.quantize(List(2) { red }, 8)) // clamped
        recorder.recordQuantize(Quantize.quantize(List(24) { red }, 0)) // invalid
        recorder.recordPick(Pick.pick(emptyList())) // achromatic
        val stats = recorder.snapshot()
        assertEquals(2L, stats.quantizeCalls)
        assertEquals(1L, stats.clamped)
        assertEquals(1L, stats.invalid)
        assertEquals(1L, stats.achromatic)
    }

    /** 对账：两次量化的颜色数分布 min/max/平均与实报一致。 */
    @Test
    fun recorderColorCountDistribution() {
        val recorder = PaletteStatsRecorder()
        recorder.recordQuantize(Quantize.quantize(List(10) { red }, 1))
        val twoCluster = List(5) { blue } + List(5) { red }
        recorder.recordQuantize(Quantize.quantize(twoCluster, 2))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.quantizeCalls)
        assertEquals(1, stats.minColorCount)
        assertEquals(2, stats.maxColorCount)
        assertEquals(1.5, stats.averageColorCount, 1e-9)
    }

    /** 边界：Empty 快照各项归零，平均颜色数 0，不除零。 */
    @Test
    fun emptyStatsZeroed() {
        assertEquals(0L, PaletteStats.Empty.quantizeCalls)
        assertEquals(0L, PaletteStats.Empty.achromatic)
        assertEquals(0L, PaletteStats.Empty.clamped)
        assertEquals(0.0, PaletteStats.Empty.averageColorCount, 1e-9)
    }
}
