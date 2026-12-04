package io.legado.app.core.text.layout.glow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 暖金辉光塔内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：级数越界钳制、阈值 / 密度越界钳制、半径逐级翻倍、分辨率逐级减半、
 * 超屏截断标 truncated、低亮度零参与、阈值附近平滑过渡、权重归一为一、falloff
 * 越界钳制、合成通道钳 0..255、统计与输入一致。单位 px，强度 / 权重为 [0,1] 实数。
 */
class GlowTowerTest {

    @Test
    fun `①levels 越界钳制并标 clamped`() {
        val tooHigh = GlowSpec.of(thresholdLum = 0.5, baseRadiusPx = 4, levels = 7, densityScale = 1.0)
        assertEquals(GlowSpec.MAX_LEVELS, tooHigh.levels)
        assertTrue(tooHigh.clamped)

        val tooLow = GlowSpec.of(thresholdLum = 0.5, baseRadiusPx = 4, levels = 0, densityScale = 1.0)
        assertEquals(GlowSpec.MIN_LEVELS, tooLow.levels)
        assertTrue(tooLow.clamped)
    }

    @Test
    fun `②threshold 与 density 越界钳制并标 clamped`() {
        val spec = GlowSpec.of(thresholdLum = 1.4, baseRadiusPx = 4, levels = 3, densityScale = -2.0)

        assertEquals(1.0, spec.thresholdLum, 1e-9)
        assertEquals(1.0, spec.densityScale, 1e-9)
        assertTrue(spec.clamped)

        val lowLum = GlowSpec.of(thresholdLum = -0.3, baseRadiusPx = 4, levels = 3, densityScale = 0.8)
        assertEquals(0.0, lowLum.thresholdLum, 1e-9)
        assertTrue(lowLum.clamped)
    }

    @Test
    fun `③各级半径逐级翻倍`() {
        val spec = GlowSpec.of(thresholdLum = 0.5, baseRadiusPx = 4, levels = 3, densityScale = 1.0)
        val tower = GlowTower.tower(spec, maxDimPx = 100_000)

        assertEquals(listOf(4, 8, 16), tower.levels.map { it.radiusPx })
        assertFalse(tower.truncated)
    }

    @Test
    fun `④相对分辨率逐级减半且步长不低于一`() {
        val spec = GlowSpec.of(thresholdLum = 0.5, baseRadiusPx = 4, levels = 3, densityScale = 1.0)
        val tower = GlowTower.tower(spec, maxDimPx = 100_000)

        val scales = tower.levels.map { it.resolutionScale }
        listOf(1.0, 0.5, 0.25).forEachIndexed { index, expected ->
            assertEquals(expected, scales[index], 1e-12)
        }
        assertTrue(tower.levels.all { it.downsample >= 1 })
        assertEquals(listOf(1, 2, 4), tower.levels.map { it.downsample })
    }

    @Test
    fun `⑤半径超出屏幕短边截断并标 truncated`() {
        val spec = GlowSpec.of(thresholdLum = 0.5, baseRadiusPx = 10, levels = 4, densityScale = 1.0)
        val tower = GlowTower.tower(spec, maxDimPx = 12)

        assertEquals(1, tower.levels.size)
        assertEquals(10, tower.levels.single().radiusPx)
        assertTrue(tower.truncated)
    }

    @Test
    fun `⑥亮度低于阈值参与强度为零`() {
        val gate = LumaGate.gate(level = 0, thresholdLum = 0.5, sampleLum = 0.1)

        assertEquals(0.0, gate.strength, 1e-12)
        assertFalse(gate.clamped)

        // 样本越界（含 >1）钳 0 并留痕：坏通道值不冒充高光。
        val over = LumaGate.gate(0, 0.5, 1.5)
        assertTrue(over.clamped)
        assertEquals(0.0, over.strength, 1e-12)
        val under = LumaGate.gate(0, 0.5, -0.2)
        assertTrue(under.clamped)
        assertEquals(0.0, under.strength, 1e-12)
    }

    @Test
    fun `⑦阈值附近平滑过渡无硬边`() {
        val threshold = 0.5
        val low = LumaGate.gate(0, threshold, 0.4).strength
        val mid = LumaGate.gate(0, threshold, 0.5).strength
        val high = LumaGate.gate(0, threshold, 0.6).strength

        assertEquals(0.0, low, 1e-12)
        assertEquals(1.0, high, 1e-12)
        assertEquals(0.5, mid, 1e-12)

        // 带内单调递增，中段既非 0 也非 1，不存在阈值处跳变。
        val a = LumaGate.gate(0, threshold, 0.45).strength
        val b = LumaGate.gate(0, threshold, 0.55).strength
        assertTrue(a > 0.0 && a < 1.0)
        assertTrue(b > 0.0 && b < 1.0)
        assertTrue(b > a)
    }

    @Test
    fun `⑧权重几何衰减且归一和为一`() {
        val weights = GlowBlend.weights(levels = 4, falloff = 0.6)

        assertEquals(1.0, weights.weights.sum(), GlowBlend.EPS)
        assertTrue(weights.weights.all { it >= 0.0 })
        // 内层最重、外层递减：几何衰减单调不增。
        assertTrue(weights.weights.zipWithNext { x, y -> x >= y }.all { it })
        assertFalse(weights.clamped)
    }

    @Test
    fun `⑨falloff 越界钳制并标 clamped`() {
        val zero = GlowBlend.weights(levels = 3, falloff = 0.0)
        assertTrue(zero.clamped)
        assertEquals(1.0, zero.weights.sum(), GlowBlend.EPS)

        val one = GlowBlend.weights(levels = 3, falloff = 1.5)
        assertTrue(one.clamped)
        assertEquals(1.0, one.weights.sum(), GlowBlend.EPS)

        val nan = GlowBlend.weights(levels = 3, falloff = Double.NaN)
        assertTrue(nan.clamped)
    }

    @Test
    fun `⑩合成通道钳在零至二百五十五`() {
        // 权重超一叠白：通道不得冲出 255。
        val overWhite = GlowBlend.composite(
            baseArgb = 0xFF000000.toInt(),
            contributions = listOf(GlowContribution(0xFFFFFFFF.toInt(), weight = 2.0)),
        )
        assertEquals(255, (overWhite ushr 16) and 0xFF)
        assertEquals(255, (overWhite ushr 8) and 0xFF)
        assertEquals(255, overWhite and 0xFF)

        // 权重超一压黑：通道不得跌破 0。
        val underBlack = GlowBlend.composite(
            baseArgb = 0xFFFFFFFF.toInt(),
            contributions = listOf(GlowContribution(0xFF000000.toInt(), weight = 2.0)),
        )
        assertEquals(0, (underBlack ushr 16) and 0xFF)
        assertEquals(0, (underBlack ushr 8) and 0xFF)
        assertEquals(0, underBlack and 0xFF)
    }

    @Test
    fun `⑪统计快照与输入一致`() {
        val spec = GlowSpec.of(thresholdLum = 0.5, baseRadiusPx = 10, levels = 7, densityScale = 1.0)
        val tower = GlowTower.tower(spec, maxDimPx = 12)
        val blend = GlowBlend.weights(levels = tower.levels.size, falloff = 0.6)
        val composite = GlowBlend.composite(
            baseArgb = 0xFF000000.toInt(),
            contributions = listOf(GlowContribution(0xFFFFFFFF.toInt(), weight = blend.weights.firstOrNull() ?: 1.0)),
        )

        val stats = GlowStats.from(spec, tower, blend.weights, composite)

        assertEquals(tower.levels.size, stats.levelCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.truncatedCount)
        assertEquals(tower.levels.sumOf { it.radiusPx }, stats.totalRadiusPx)
        assertEquals(blend.weights, stats.weights)
        assertEquals(255.0, stats.meanChannel, 1e-9)
    }
}
