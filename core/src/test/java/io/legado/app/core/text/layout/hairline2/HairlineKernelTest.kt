package io.legado.app.core.text.layout.hairline2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 发丝线宽分档内核单测：档位数密度换算、非法密度回落、发丝标记与补偿单调、
 * 亚像素吸附与 adjusted/invalid 标记、虚线画段下限、双线间距下限、未知型回落、统计一致。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class HairlineKernelTest {

    /** ① 各档按密度 2.0 换算 px：0.5/0.75/1.0/1.5 dp 对应 1.0/1.5/2.0/3.0 px。 */
    @Test
    fun `tier widths convert dp to px by density`() {
        val density = 2F
        assertEquals(1.0F, StrokeScaleFactory.scale(HairlineWidthTier.HALF, density).px, 1e-6F)
        assertEquals(1.5F, StrokeScaleFactory.scale(HairlineWidthTier.THREE_QUARTER, density).px, 1e-6F)
        assertEquals(2.0F, StrokeScaleFactory.scale(HairlineWidthTier.ONE, density).px, 1e-6F)
        assertEquals(3.0F, StrokeScaleFactory.scale(HairlineWidthTier.ONE_HALF, density).px, 1e-6F)
    }

    /** ② 密度 ≤0 判 invalid：回落 1.0 档、标 assumed，按兜底密度 1:1 折算。 */
    @Test
    fun `nonpositive density falls back to one tier assumed`() {
        for (bad in listOf(0F, -1F)) {
            val result = StrokeScaleFactory.scale(HairlineWidthTier.HALF, bad)
            assertTrue(result.assumed)
            assertEquals(HairlineWidthTier.ONE, result.tier)
            assertEquals(1.0F, result.px, 1e-6F)
        }
    }

    /** ③ 换算后宽低于 0.5px 标 hairline。 */
    @Test
    fun `subvisible width flagged hairline`() {
        val result = StrokeScaleFactory.scale(HairlineWidthTier.HALF, 0.5F)
        assertEquals(0.25F, result.px, 1e-6F)
        assertTrue(result.hairline)
    }

    /** ④ 补偿系数随线宽增大单调递减；非发丝补偿为 1。 */
    @Test
    fun `compensation decreases monotonically with width`() {
        val thin = StrokeScaleFactory.scale(HairlineWidthTier.HALF, 0.4F)
        val mid = StrokeScaleFactory.scale(HairlineWidthTier.HALF, 2F / 3F)
        val normal = StrokeScaleFactory.scale(HairlineWidthTier.HALF, 2F)
        assertTrue(thin.hairline)
        assertTrue(mid.hairline)
        assertFalse(normal.hairline)
        assertTrue(thin.compensation > mid.compensation)
        assertTrue(mid.compensation > normal.compensation)
        assertEquals(1.0F, normal.compensation, 1e-6F)
    }

    /** ⑤ 细线中心就近吸附到半格：1.3 → 1.5，偏移 0.2。 */
    @Test
    fun `center snaps to half grid`() {
        val result = Align.align(1.3F, 0.5F)
        assertEquals(1.5F, result.snapped, 1e-6F)
        assertEquals(0.2F, result.offset, 1e-6F)
        assertFalse(result.invalid)
    }

    /** ⑥ 已落在格点上不挪动：offset 为 0，不标 adjusted。 */
    @Test
    fun `already on grid not marked adjusted`() {
        val result = Align.align(1.5F, 0.5F)
        assertEquals(0F, result.offset, 1e-6F)
        assertFalse(result.adjusted)
        assertFalse(result.invalid)
    }

    /** ⑦ 锚点偏移超半像素判 invalid：回落不挪，offset 归 0，不标 adjusted。 */
    @Test
    fun `offset beyond half pixel invalid and reverts`() {
        val result = Align.alignAnchor(1.3F, 2.5F)
        assertTrue(result.invalid)
        assertEquals(0F, result.offset, 1e-6F)
        assertFalse(result.adjusted)
        assertEquals(1.3F, result.snapped, 1e-6F)
    }

    /** ⑧ 虚线画段低于最小可见长被抬到 0.5px；缝宽同口径兜底。 */
    @Test
    fun `dash raised to minimum visible length`() {
        val style = LineStyleFactory.resolve("dashed", 0.2F, 0.2F, 0.5F, 0F)
        assertEquals(LineStyleKind.DASHED, style.kind)
        assertFalse(style.assumed)
        assertEquals(StrokeScaleFactory.MIN_VISIBLE_PX, style.dashPx, 1e-6F)
        assertEquals(StrokeScaleFactory.MIN_VISIBLE_PX, style.gapPx, 1e-6F)
    }

    /** ⑨ 双线间距低于两倍线宽被抬升，防止糊成一条。 */
    @Test
    fun `double spacing kept above width floor`() {
        val style = LineStyleFactory.resolve("double", 0F, 0F, 0.8F, 0.5F)
        assertEquals(LineStyleKind.DOUBLE, style.kind)
        assertFalse(style.assumed)
        assertEquals(1.6F, style.spacingPx, 1e-6F)
    }

    /** ⑩ 未知线型名 assumed 回落实线，几何量归零。 */
    @Test
    fun `unknown style assumed fallback solid`() {
        val style = LineStyleFactory.resolve("wavy", 0.2F, 0.2F, 0.5F, 0.5F)
        assertEquals(LineStyleKind.SOLID, style.kind)
        assertTrue(style.assumed)
        assertEquals(0F, style.dashPx, 1e-6F)
        assertEquals(0F, style.gapPx, 1e-6F)
        assertEquals(0F, style.spacingPx, 1e-6F)
    }

    /** ⑪ 统计快照：各档次数、hairline/adjusted 计数、发丝平均补偿；空快照归零。 */
    @Test
    fun `stats tally tier flags and average compensation`() {
        val samples = listOf(
            HairlineSample(HairlineWidthTier.HALF, hairline = true, adjusted = false, compensation = 2F),
            HairlineSample(HairlineWidthTier.ONE, hairline = false, adjusted = true, compensation = 1F),
            HairlineSample(HairlineWidthTier.HALF, hairline = true, adjusted = true, compensation = 1.5F),
        )
        val stats = HairlineStats.ofSamples(samples)
        assertEquals(2, stats.tierCounts[HairlineWidthTier.HALF])
        assertEquals(1, stats.tierCounts[HairlineWidthTier.ONE])
        assertEquals(2, stats.hairlineCount)
        assertEquals(2, stats.adjustedCount)
        assertEquals(1.75F, stats.averageCompensation, 1e-6F)

        assertTrue(HairlineStats.Empty.tierCounts.isEmpty())
        assertEquals(0, HairlineStats.Empty.hairlineCount)
        assertEquals(0, HairlineStats.Empty.adjustedCount)
        assertEquals(0F, HairlineStats.Empty.averageCompensation, 1e-6F)
    }
}
