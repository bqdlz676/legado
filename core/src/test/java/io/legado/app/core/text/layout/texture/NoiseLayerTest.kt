package io.legado.app.core.text.layout.texture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 噪声与质感层单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑧：同坐标同种子相等、不同种子不同、非有限坐标兜底、octaves 越界钳制、
 * lacunarity / gain 越界钳制、分形输出落在幅度内、strength / scale 越界钳制、
 * 四种 kind 区分度；附合法参数不标 clamped、幅度零兜底两条边界用例。
 */
class NoiseLayerTest {

    @Test
    fun `①同坐标同种子噪声必等`() {
        val first = ValueNoise.at(7.3, 2.1, 11L)
        val second = ValueNoise.at(7.3, 2.1, 11L)

        assertEquals(first.value, second.value, 1e-12)
        assertEquals(first.clamped, second.clamped)
    }

    @Test
    fun `②不同种子噪声不同且落在负一到一`() {
        val values = listOf(1L, 2L, 3L).map { ValueNoise.at(7.0, 19.0, it).value }

        assertEquals(3, values.distinct().size)
        assertTrue(values.all { it >= -1.0 && it <= 1.0 })
    }

    @Test
    fun `③非有限坐标按零处理并标 clamped`() {
        val nanX = ValueNoise.at(Double.NaN, 3.0, 5L)
        val infY = ValueNoise.at(3.0, Double.POSITIVE_INFINITY, 5L)
        val negInfX = ValueNoise.at(Double.NEGATIVE_INFINITY, 3.0, 5L)

        listOf(nanX, infY, negInfX).forEach { sample ->
            assertEquals(0.0, sample.value, 1e-12)
            assertTrue(sample.clamped)
        }
    }

    @Test
    fun `④octaves 越界钳制并标 clamped`() {
        val tooFew = FractalNoise.sample(1.0, 2.0, 1L, octaves = 0, lacunarity = 2.0, gain = 0.5, amplitude = 1.0)
        val tooMany = FractalNoise.sample(1.0, 2.0, 1L, octaves = 9, lacunarity = 2.0, gain = 0.5, amplitude = 1.0)

        assertTrue(tooFew.clamped)
        assertTrue(tooMany.clamped)

        val low = FractalNoise.sample(1.0, 2.0, 1L, octaves = 1, lacunarity = 2.0, gain = 0.5, amplitude = 1.0)
        val high = FractalNoise.sample(1.0, 2.0, 1L, octaves = 6, lacunarity = 2.0, gain = 0.5, amplitude = 1.0)
        assertFalse(low.clamped)
        assertFalse(high.clamped)
    }

    @Test
    fun `⑤lacunarity 与 gain 越界钳制并标 clamped`() {
        val badLac = FractalNoise.sample(1.0, 2.0, 1L, octaves = 2, lacunarity = 1.0, gain = 0.5, amplitude = 1.0)
        val nanLac = FractalNoise.sample(1.0, 2.0, 1L, octaves = 2, lacunarity = Double.NaN, gain = 0.5, amplitude = 1.0)
        val zeroGain = FractalNoise.sample(1.0, 2.0, 1L, octaves = 2, lacunarity = 2.0, gain = 0.0, amplitude = 1.0)
        val bigGain = FractalNoise.sample(1.0, 2.0, 1L, octaves = 2, lacunarity = 2.0, gain = 1.5, amplitude = 1.0)
        val nanGain = FractalNoise.sample(1.0, 2.0, 1L, octaves = 2, lacunarity = 2.0, gain = Double.NaN, amplitude = 1.0)

        listOf(badLac, nanLac, zeroGain, bigGain, nanGain).forEach { assertTrue(it.clamped) }

        val ok = FractalNoise.sample(1.0, 2.0, 1L, octaves = 2, lacunarity = 2.0, gain = 0.5, amplitude = 1.0)
        assertFalse(ok.clamped)
    }

    @Test
    fun `⑥分形输出落在正负幅度内`() {
        val amplitude = 0.4
        repeat(12) { i ->
            val sample = FractalNoise.sample(
                x = i * 1.7,
                y = i * 0.9,
                seed = i.toLong(),
                octaves = 3,
                lacunarity = 2.0,
                gain = 0.5,
                amplitude = amplitude,
            )
            assertTrue(sample.value >= -amplitude - 1e-12)
            assertTrue(sample.value <= amplitude + 1e-12)
        }
    }

    @Test
    fun `⑦strength 与 scale 越界钳制并标 clamped`() {
        val bigStrength = TextureLayer.of(TextureKind.PAPER_FIBER, strength = 1.3, scalePx = 32.0)
        val negStrength = TextureLayer.of(TextureKind.INK_EDGE, strength = -0.2, scalePx = 32.0)
        val nanStrength = TextureLayer.of(TextureKind.GOLD_GRAIN, strength = Double.NaN, scalePx = 32.0)
        val negScale = TextureLayer.of(TextureKind.SEAL_MOTTLE, strength = 0.8, scalePx = -3.0)
        val nanScale = TextureLayer.of(TextureKind.PAPER_FIBER, strength = 0.8, scalePx = Double.NaN)

        listOf(bigStrength, negStrength, nanStrength, negScale, nanScale).forEach { assertTrue(it.clamped) }
        assertEquals(1.0, bigStrength.strength, 1e-12)
        assertEquals(0.0, negStrength.strength, 1e-12)
        assertEquals(0.0, nanStrength.strength, 1e-12)
        assertEquals(1.0, negScale.scalePx, 1e-12)
        assertEquals(1.0, nanScale.scalePx, 1e-12)

        val ok = TextureLayer.of(TextureKind.PAPER_FIBER, strength = 0.8, scalePx = 32.0)
        assertFalse(ok.clamped)
    }

    @Test
    fun `⑧四种 kind 输出有区分度`() {
        val points = listOf(47.2 to 91.8, 12.5 to 7.7, 103.1 to 55.6)
        val bestDistinct = points.maxOf { (px, py) ->
            enumValues<TextureKind>().map { kind ->
                TextureLayer.of(kind, strength = 1.0, scalePx = 24.0).sampleAt(px, py, 42L)
            }.distinct().size
        }
        assertTrue(bestDistinct >= 3)
    }

    @Test
    fun `附一副参数合法时不标 clamped`() {
        val layer = TextureLayer.of(TextureKind.GOLD_GRAIN, strength = 0.6, scalePx = 16.0)
        assertFalse(layer.clamped)
    }

    @Test
    fun `附二幅度零兜零不抛`() {
        val sample = FractalNoise.sample(1.0, 2.0, 1L, octaves = 3, lacunarity = 2.0, gain = 0.5, amplitude = 0.0)
        assertEquals(0.0, sample.value, 1e-12)
        assertTrue(sample.clamped)
    }
}
