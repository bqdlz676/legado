package io.legado.app.core.text.layout.ladder2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 层级参数裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖①depth <1 归 1 标 assumed；②sizeScale ≤0 或 >1.6 回落默认标 assumed；
 * ③gapBeforeLines <0 钳 0 标 clamped；④keepWithNextLines <0 归 0。
 */
class LevelTest {

    @Test
    fun `depth 小于 1 归 1 并标 assumed`() {
        // 改坏：depth 未归 1，或坏值未标 invalid / assumed，即红。
        val level = Level.of(
            depthRaw = 0,
            sizeScaleRaw = 1.2f,
            gapBeforeLinesRaw = 2,
            keepWithNextLinesRaw = 1,
        )
        assertEquals(1, level.depth)
        assertTrue(level.invalid)
        assertTrue(level.assumed)
        assertFalse(level.clamped)
    }

    @Test
    fun `sizeScale 非正或超上限回落层默认并标 assumed`() {
        // 改坏：越界倍率未回落默认，或未标 invalid / assumed，即红。
        val zero = Level.of(2, 0f, 1, 1)
        assertTrue(zero.invalid)
        assertTrue(zero.assumed)
        assertEquals(Level.defaultSizeScaleFor(2), zero.sizeScale, 0.001f)

        val neg = Level.of(2, -0.5f, 1, 1)
        assertTrue(neg.invalid)
        assertTrue(neg.assumed)
        assertEquals(Level.defaultSizeScaleFor(2), neg.sizeScale, 0.001f)

        val over = Level.of(3, 1.7f, 1, 1)
        assertTrue(over.invalid)
        assertTrue(over.assumed)
        assertEquals(Level.defaultSizeScaleFor(3), over.sizeScale, 0.001f)
    }

    @Test
    fun `gapBeforeLines 负值钳 0 标 clamped`() {
        // 改坏：负间距未钳 0，或未标 clamped，即红。
        val level = Level.of(2, 1.1f, gapBeforeLinesRaw = -3, keepWithNextLinesRaw = 1)
        assertEquals(0, level.gapBeforeLines)
        assertTrue(level.clamped)
        assertFalse(level.invalid)
    }

    @Test
    fun `keepWithNextLines 负值归 0`() {
        // 改坏：连带行数未归 0，即红。
        val level = Level.of(2, 1.1f, 1, keepWithNextLinesRaw = -2)
        assertEquals(0, level.keepWithNextLines)
        assertFalse(level.clamped)
    }
}
