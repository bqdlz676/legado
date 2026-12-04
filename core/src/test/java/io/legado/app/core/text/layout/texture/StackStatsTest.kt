package io.legado.app.core.text.layout.texture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 质感叠加与统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑨–⑪：多层按 strength 加权且钳在 [-1,1]、超层数上限截断标 truncated、
 * 统计与输入一致；附零强度不贡献、上限非法兜底、空样本统计记零三条边界用例。
 */
class StackStatsTest {

    private fun layer(kind: TextureKind, strength: Double, scalePx: Double = 24.0): TextureLayer =
        TextureLayer.of(kind, strength, scalePx)

    @Test
    fun `⑨多层叠加按 strength 加权并钳在负一到一`() {
        val layers = listOf(
            layer(TextureKind.PAPER_FIBER, strength = 0.7),
            layer(TextureKind.INK_EDGE, strength = 0.4),
            layer(TextureKind.GOLD_GRAIN, strength = 0.2),
        )
        val x = 31.4
        val y = 17.8
        val seed = 9L

        val expectedRaw = layers.sumOf { it.strength * it.sampleAt(x, y, seed) }
        val expected = expectedRaw.coerceIn(-1.0, 1.0)

        val result = TextureStack.stack(layers, x, y, seed)
        assertEquals(expected, result.value, 1e-12)
        assertFalse(result.truncated)
        assertEquals(0, result.droppedCount)

        repeat(10) { i ->
            val bound = TextureStack.stack(layers, i * 2.3, i * 1.1, seed)
            assertTrue(bound.value >= -1.0)
            assertTrue(bound.value <= 1.0)
        }
    }

    @Test
    fun `⑩超层数上限截断并标 truncated`() {
        val layers = enumValues<TextureKind>().flatMap { kind ->
            listOf(layer(kind, 0.5), layer(kind, 0.5))
        }
        assertEquals(8, layers.size)

        val capped = TextureStack.stack(layers, 5.0, 6.0, 1L, maxLayers = 4)
        assertTrue(capped.truncated)
        assertEquals(4, capped.droppedCount)
        assertEquals(4, layers.size - capped.droppedCount)

        val withinCap = TextureStack.stack(layers.take(3), 5.0, 6.0, 1L)
        assertFalse(withinCap.truncated)
        assertEquals(0, withinCap.droppedCount)
    }

    @Test
    fun `⑪统计快照与输入一致`() {
        val layers = listOf(
            layer(TextureKind.PAPER_FIBER, strength = 0.8),
            layer(TextureKind.PAPER_FIBER, strength = 1.3), // 越界被钳，clamped 记 1
            layer(TextureKind.INK_EDGE, strength = 0.5),
        )
        val samples = listOf(0.2, -0.4, 0.6)

        val stats = TextureStats.from(layers, samples, droppedCount = 1)

        assertEquals(3, stats.layerCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.truncatedCount)
        assertEquals(0.4 / 3.0, stats.meanValue, 1e-12)
        assertEquals(0.4, stats.meanAbsValue, 1e-12)
        assertEquals(0.6, stats.maxAbsValue, 1e-12)
        assertEquals(2, stats.kindCounts[TextureKind.PAPER_FIBER])
        assertEquals(1, stats.kindCounts[TextureKind.INK_EDGE])
        assertEquals(null, stats.kindCounts[TextureKind.GOLD_GRAIN])
    }

    @Test
    fun `附一零强度层不贡献叠加值`() {
        val plain = listOf(layer(TextureKind.GOLD_GRAIN, strength = 0.6))
        val withZero = plain + layer(TextureKind.SEAL_MOTTLE, strength = 0.0)

        assertEquals(
            TextureStack.stack(plain, 4.0, 8.0, 3L).value,
            TextureStack.stack(withZero, 4.0, 8.0, 3L).value,
            1e-12,
        )
    }

    @Test
    fun `附二层数上限非法回退默认值`() {
        val layers = List(6) { layer(TextureKind.PAPER_FIBER, 0.5) }
        val result = TextureStack.stack(layers, 1.0, 1.0, 1L, maxLayers = 0)

        assertTrue(result.truncated)
        assertEquals(layers.size - TextureStack.DEFAULT_MAX_LAYERS, result.droppedCount)
    }

    @Test
    fun `附三空样本统计记零不除零`() {
        val stats = TextureStats.from(emptyList(), emptyList(), droppedCount = 0)

        assertEquals(0, stats.layerCount)
        assertEquals(0.0, stats.meanValue, 1e-12)
        assertEquals(0.0, stats.meanAbsValue, 1e-12)
        assertEquals(0.0, stats.maxAbsValue, 1e-12)
        assertTrue(stats.kindCounts.isEmpty())
    }
}
