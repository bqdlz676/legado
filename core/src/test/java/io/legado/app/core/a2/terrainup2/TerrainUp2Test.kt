package io.legado.app.core.a2.terrainup2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * terrainup2 三件（Height / Smooth / TerrainStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：越界边缘钳位标 clamped；系数 ≤0 或非有限判 invalid
 * 回退倍率 1；权重和不为 1 标 renormalized 并归一；偶核上调为奇标 invalid；
 * 统计采样次数、三类边界计数、极值与平均坡度对账。每条用例标注改坏哪条规则会红。
 */
class TerrainUp2Test {

    private val grid = listOf(
        listOf(1.0, 2.0, 3.0),
        listOf(4.0, 5.0, 6.0),
        listOf(7.0, 8.0, 9.0),
    )

    /** 正常：命中格高度按隆升系数放大，无钳位、无非法。 */
    @Test
    fun normalSampleScalesByFactor() {
        val s = Height.sample(grid, 1, 1, 2.0)
        assertFalse(s.clamped)
        assertFalse(s.invalid)
        assertEquals(10.0, s.value, 1e-9)
    }

    /** 非法：系数为 0 判 invalid，倍率回退 1，高度原样保留。 */
    @Test
    fun zeroFactorIsInvalidFallsBackToOne() {
        val s = Height.sample(grid, 0, 0, 0.0)
        assertTrue(s.invalid)
        assertFalse(s.clamped)
        assertEquals(1.0, s.value, 1e-9)
    }

    /** 非法：负系数同样判 invalid，不取负放大把地势翻到基底以下。 */
    @Test
    fun negativeFactorIsInvalid() {
        val s = Height.sample(grid, 2, 2, -3.0)
        assertTrue(s.invalid)
        assertEquals(9.0, s.value, 1e-9)
    }

    /** 非法：系数非有限值判 invalid，回退倍率 1。 */
    @Test
    fun nonFiniteFactorIsInvalid() {
        val s = Height.sample(grid, 0, 0, Double.NaN)
        assertTrue(s.invalid)
        assertEquals(1.0, s.value, 1e-9)
    }

    /** 边界：行号越界沿上/下边缘钳位，标 clamped，不取 0 高度黑洞。 */
    @Test
    fun outOfRangeRowClampsToEdge() {
        val top = Height.sample(grid, -5, 1, 1.0)
        assertTrue(top.clamped)
        assertEquals(2.0, top.value, 1e-9)
        val bottom = Height.sample(grid, 99, 1, 1.0)
        assertTrue(bottom.clamped)
        assertEquals(8.0, bottom.value, 1e-9)
    }

    /** 边界：列号越界沿左/右边缘钳位，标 clamped。 */
    @Test
    fun outOfRangeColClampsToEdge() {
        val left = Height.sample(grid, 1, -2, 1.0)
        assertTrue(left.clamped)
        assertEquals(4.0, left.value, 1e-9)
        val right = Height.sample(grid, 1, 7, 1.0)
        assertTrue(right.clamped)
        assertEquals(6.0, right.value, 1e-9)
    }

    /** 边界：空高度图返 Empty 兜底，非法置位、高度取平缓基底 0。 */
    @Test
    fun emptyGridReturnsEmptyFallback() {
        val s = Height.sample(emptyList(), 0, 0, 1.0)
        assertTrue(s.invalid)
        assertEquals(0.0, s.value, 1e-9)
        assertFalse(s.clamped)
    }

    /** 非法：源高度非有限值判 invalid，结果归 0 不污染极值累计。 */
    @Test
    fun nonFiniteSourceIsInvalid() {
        val dirty = listOf(listOf(Double.POSITIVE_INFINITY))
        val s = Height.sample(dirty, 0, 0, 1.0)
        assertTrue(s.invalid)
        assertEquals(0.0, s.value, 1e-9)
    }

    /** 正常：常数高度场经归一核卷积后仍为常数，不被核口径抬高压低。 */
    @Test
    fun constantFieldStaysConstant() {
        val v = 2.0
        constField(listOf(3, 3), v).let { field ->
            val r = Smooth.convolve(field, listOf(0.25, 0.5, 0.25))
            assertFalse(r.invalid)
            assertFalse(r.renormalized)
            for (row in r.grid) {
                for (h in row) assertEquals(v, h, 1e-9)
            }
        }
    }

    /** 边界：权重和不为 1 标 renormalized，归一后常数场仍保持常数。 */
    @Test
    fun weightSumNotOneIsRenormalized() {
        val field = constField(listOf(3, 3), 4.0)
        val r = Smooth.convolve(field, listOf(2.0, 4.0, 2.0))
        assertTrue(r.renormalized)
        assertFalse(r.invalid)
        for (row in r.grid) {
            for (h in row) assertEquals(4.0, h, 1e-9)
        }
    }

    /** 非法：偶数核截末位上调为奇并标 invalid，不产出无中心格的对称卷积。 */
    @Test
    fun evenKernelIsInvalidBumpedToOdd() {
        val field = constField(listOf(3, 3), 1.0)
        val r = Smooth.convolve(field, listOf(1.0, 1.0))
        assertTrue(r.invalid)
        assertEquals(3, r.grid.size)
        for (row in r.grid) for (h in row) assertEquals(1.0, h, 1e-9)
    }

    /** 边界：空高度图返空结果并标 invalid，不抛除零或越界。 */
    @Test
    fun emptyGridConvolveIsInvalid() {
        val r = Smooth.convolve(emptyList(), listOf(0.5, 0.5))
        assertTrue(r.invalid)
        assertTrue(r.grid.isEmpty())
    }

    /** 边界：空权重表判 invalid，不拿空核去卷积。 */
    @Test
    fun emptyWeightsAreInvalid() {
        val r = Smooth.convolve(grid, emptyList())
        assertTrue(r.invalid)
        assertTrue(r.grid.isEmpty())
    }

    /** 对账：有效采样计入次数，钳位单独累计；非法样本不占次数。 */
    @Test
    fun statsCountSamplesAndClampedSeparately() {
        val recorder = TerrainStatsRecorder()
        recorder.record(Height.sample(grid, 1, 1, 2.0))
        recorder.record(Height.sample(grid, -1, 1, 1.0))
        recorder.record(Height.sample(grid, 0, 0, 0.0))
        val s = recorder.snapshot()
        assertEquals(2L, s.sampleCount)
        assertEquals(1L, s.clampedCount)
        assertEquals(1L, s.invalidCount)
    }

    /** 对账：卷积的重归一与非法事件分别累计；极值与平均坡度按高度场摊。 */
    @Test
    fun statsFoldElevationsAndSlope() {
        val recorder = TerrainStatsRecorder()
        recorder.recordElevations(grid)
        val r = Smooth.convolve(constField(listOf(3, 3), 4.0), listOf(2.0, 4.0, 2.0))
        recorder.recordSmooth(r)
        val s = recorder.snapshot()
        assertEquals(1L, s.renormalizedCount)
        assertEquals(9.0, s.maxHeight, 1e-9)
        assertEquals(1.0, s.minHeight, 1e-9)
        // 依生产件 KDoc：平滑场（常数 4.0，零坡度）并入坡度累计；网格 slopeSum 24/12 边=2.0，
        // 叠加常数场 12 条零坡度邻边后摊薄为 24/24=1.0。
        assertEquals(1.0, s.avgSlope, 1e-9)
    }

    /** 对账：空基线各项归零，平均坡度空场返 0 不除零。 */
    @Test
    fun emptyBaselineIsZeroed() {
        val s = TerrainStatsRecorder().snapshot()
        assertEquals(TerrainStats.Empty, s)
        assertEquals(0.0, s.avgSlope, 1e-9)
    }

    private fun constField(size: List<Int>, value: Double): List<List<Double>> =
        List(size[0]) { List(size[1]) { value } }
}
