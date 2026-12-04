package io.legado.app.core.text.layout.frost

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨砂毛玻璃内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：负半径钳制、内收底线、强度越界钳制、核归一化、半径零退化、核对称、
 * 采样区塌陷、噪点确定性、种子差异性、强度零兜底、统计一致；附正常窗口几何、
 * 空样本兜底、批次汇总、非有限强度落零四条边界用例。单位 px，强度为 [0,1] 实数。
 */
class FrostGlassTest {

    @Test
    fun `①负模糊半径钳到零并标 clamped`() {
        val spec = FrostSpec.of(blurRadiusPx = -7, insetPx = 4, grainStrength = 0.5, glowStrength = 0.5)

        assertEquals(0, spec.blurRadiusPx)
        assertTrue(spec.clamped)
    }

    @Test
    fun `②inset 不小于半径一半向上取整`() {
        val even = FrostSpec.of(blurRadiusPx = 10, insetPx = 0, grainStrength = 0.5, glowStrength = 0.5)
        assertEquals(5, even.insetPx)

        val odd = FrostSpec.of(blurRadiusPx = 5, insetPx = 0, grainStrength = 0.5, glowStrength = 0.5)
        assertEquals(3, odd.insetPx)

        // 显式给足内收时不被底线压回。
        val ample = FrostSpec.of(blurRadiusPx = 5, insetPx = 12, grainStrength = 0.5, glowStrength = 0.5)
        assertEquals(12, ample.insetPx)
    }

    @Test
    fun `③颗粒辉光越界钳制并标 clamped`() {
        val spec = FrostSpec.of(blurRadiusPx = 6, insetPx = 3, grainStrength = 1.4, glowStrength = -0.2)

        assertEquals(1.0, spec.grainStrength, 1e-9)
        assertEquals(0.0, spec.glowStrength, 1e-9)
        assertTrue(spec.clamped)
    }

    @Test
    fun `④高斯核归一化权重和为一`() {
        val kernel = BlurKernel.kernel(8)

        assertFalse(kernel.invalid)
        assertEquals(1.0, kernel.weights.sum(), BlurKernel.EPS)
        assertTrue(kernel.weights.all { it >= 0.0 })
    }

    @Test
    fun `⑤半径零返单点权重一不抛`() {
        val zero = BlurKernel.kernel(0)
        assertEquals(1, zero.weights.size)
        assertEquals(1.0, zero.weights.single(), 1e-12)
        assertFalse(zero.invalid)

        val neg = BlurKernel.kernel(-4)
        assertEquals(1, neg.weights.size)
        assertEquals(1.0, neg.weights.single(), 1e-12)
    }

    @Test
    fun `⑥高斯核左右对称`() {
        val weights = BlurKernel.kernel(6).weights

        for (i in weights.indices) {
            assertEquals(weights[i], weights[weights.lastIndex - i], 1e-12)
        }
    }

    @Test
    fun `⑦采样区宽高不大于零判 collapsed`() {
        val spec = FrostSpec.of(blurRadiusPx = 12, insetPx = 12, grainStrength = 0.5, glowStrength = 0.5)

        val tiny = InsetWindow.window(20, 20, spec)
        assertTrue(tiny.collapsed)
        assertEquals(0, tiny.widthPx)
        assertEquals(0, tiny.heightPx)

        val empty = InsetWindow.window(0, 160, spec)
        assertTrue(empty.collapsed)
    }

    @Test
    fun `⑧同坐标同种子噪点必等`() {
        val first = Grain.grainAt(120, 340, 7L, 0.8)
        val second = Grain.grainAt(120, 340, 7L, 0.8)

        assertEquals(first, second, 1e-12)
    }

    @Test
    fun `⑨不同种子噪点不同且落在负一到一`() {
        val values = listOf(1L, 2L, 3L).map { Grain.grainAt(7, 19, it, 1.0) }

        assertEquals(3, values.distinct().size)
        assertTrue(values.all { it >= -1.0 && it <= 1.0 })
    }

    @Test
    fun `⑩强度不大于零噪点为零`() {
        assertEquals(0.0, Grain.grainAt(5, 6, 1L, 0.0), 1e-12)
        assertEquals(0.0, Grain.grainAt(5, 6, 1L, -0.5), 1e-12)
        assertEquals(0.0, Grain.grainAt(5, 6, 1L, Double.NaN), 1e-12)
    }

    @Test
    fun `⑪统计快照与输入一致`() {
        val spec = FrostSpec.of(blurRadiusPx = -2, insetPx = 10, grainStrength = 0.5, glowStrength = 0.5)
        val kernel = BlurKernel.kernel(6)
        val window = InsetWindow.window(200, 160, spec)
        val grains = listOf(0.2, -0.4, 0.6)
        val glows = listOf(0.3, 0.9)

        val stats = FrostStats.from(spec, kernel, window, 200, 160, grains, glows)

        assertEquals(1, stats.clampedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0, stats.collapsedCount)
        // 采样区 180×140，整层 200×160，面积比 25200 / 32000。
        assertEquals(25200.0 / 32000.0, stats.sampleAreaRatio, 1e-12)
        assertEquals(0.4, stats.meanAbsGrain, 1e-12)
        assertEquals(0.6, stats.meanGlow, 1e-12)
    }

    @Test
    fun `附一正常内收窗口几何正确`() {
        val spec = FrostSpec.of(blurRadiusPx = 6, insetPx = 10, grainStrength = 0.5, glowStrength = 0.5)
        val window = InsetWindow.window(200, 160, spec)

        assertFalse(window.collapsed)
        assertEquals(10, window.leftX)
        assertEquals(10, window.topY)
        assertEquals(190, window.rightX)
        assertEquals(150, window.bottomY)
        assertEquals(180, window.widthPx)
        assertEquals(140, window.heightPx)
    }

    @Test
    fun `附二空样本均值记零整层面积非正占比记零`() {
        val stats = FrostStats.from(null, null, null, 0, 0, emptyList(), emptyList())

        assertEquals(0, stats.clampedCount)
        assertEquals(0.0, stats.sampleAreaRatio, 1e-12)
        assertEquals(0.0, stats.meanAbsGrain, 1e-12)
        assertEquals(0.0, stats.meanGlow, 1e-12)
    }

    @Test
    fun `附三批次汇总次数累加均值占比取各页平均`() {
        val spec = FrostSpec.of(2, 1, 0.5, 0.5)
        val page = FrostStats.from(
            spec,
            BlurKernel.kernel(2),
            InsetWindow.window(80, 60, spec),
            80,
            60,
            listOf(0.3),
            listOf(0.2),
        )

        val summary = FrostStats.summarize(listOf(page, page))
        assertEquals(0, summary.clampedCount)
        assertEquals(0, summary.invalidCount)
        assertEquals(0, summary.collapsedCount)
        assertEquals(page.meanAbsGrain, summary.meanAbsGrain, 1e-12)
        assertEquals(page.meanGlow, summary.meanGlow, 1e-12)
        assertEquals(page.sampleAreaRatio, summary.sampleAreaRatio, 1e-12)
        assertEquals(0, FrostStats.summarize(emptyList()).clampedCount)
    }

    @Test
    fun `附四非有限强度规格落零并标 clamped`() {
        val spec = FrostSpec.of(4, 2, Double.NaN, Double.POSITIVE_INFINITY)

        assertTrue(spec.clamped)
        assertEquals(0.0, spec.grainStrength, 1e-12)
        assertEquals(1.0, spec.glowStrength, 1e-12)
    }
}
