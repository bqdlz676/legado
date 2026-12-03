package io.legado.app.core.text.layout.shadow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 层级 / 单层 / 色偏内核单测（纯 JVM，只用 org.junit 与同包类型）。
 *
 * 覆盖派单 ①②③④⑤⑨：层级越界钳制、平面层零投影、负模糊钳制、不透明度越界钳制、
 * 全零判空、混色按比例插值；附非有限值兜底与通道回端点边界用例。
 */
class ElevationLayerTintTest {

    @Test
    fun `①level 越界钳到端点并标 clamped`() {
        val below = Elevation.of(level = -3)
        assertEquals(0, below.level)
        assertTrue(below.clamped)
        assertTrue(below.flat)

        val above = Elevation.of(level = 9)
        assertEquals(Elevation.MAX_LEVEL, above.level)
        assertTrue(above.clamped)
        assertFalse(above.flat)
    }

    @Test
    fun `②level 0 标 flat 且投影为空`() {
        val flat = Elevation.of(level = 0)
        assertTrue(flat.flat)
        assertFalse(flat.clamped)
        assertEquals(0, flat.offsetPx)
        assertEquals(0, flat.blurPx)

        val stack = StackShadow.stack(level = 0, elevation = flat, densityScale = 1.0, keyLightDeg = 90.0)
        assertTrue(stack.contact.isEmpty)
        assertTrue(stack.ambient.isEmpty)
    }

    @Test
    fun `③blurPx 负值钳到零并标 clamped`() {
        val layer = ShadowLayer.of(dx = 1.0, dy = 2.0, blurPx = -5, alpha = 0.4, tintArgb = 0xFF000000L.toInt())
        assertEquals(0, layer.blurPx)
        assertTrue(layer.clamped)
    }

    @Test
    fun `④alpha 越界钳回端点并标 clamped`() {
        val high = ShadowLayer.of(dx = 0.0, dy = 0.0, blurPx = 4, alpha = 1.7, tintArgb = 0xFF000000L.toInt())
        assertEquals(1.0, high.alpha, 1e-12)
        assertTrue(high.clamped)

        val low = ShadowLayer.of(dx = 0.0, dy = 0.0, blurPx = 4, alpha = -0.3, tintArgb = 0xFF000000L.toInt())
        assertEquals(0.0, low.alpha, 1e-12)
        assertTrue(low.clamped)
    }

    @Test
    fun `⑤isEmpty 判全零`() {
        val zero = ShadowLayer.of(dx = 0.0, dy = 0.0, blurPx = 0, alpha = 0.0, tintArgb = 0xFF000000L.toInt())
        assertTrue(zero.isEmpty)

        val moved = ShadowLayer.of(dx = 0.0, dy = 1.0, blurPx = 0, alpha = 0.0, tintArgb = 0xFF000000L.toInt())
        assertFalse(moved.isEmpty)

        val blurred = ShadowLayer.of(dx = 0.0, dy = 0.0, blurPx = 1, alpha = 0.0, tintArgb = 0xFF000000L.toInt())
        assertFalse(blurred.isEmpty)

        val visible = ShadowLayer.of(dx = 0.0, dy = 0.0, blurPx = 0, alpha = 0.1, tintArgb = 0xFF000000L.toInt())
        assertFalse(visible.isEmpty)
    }

    @Test
    fun `⑨混色按 mixRatio 通道线性插值`() {
        val base = 0xFF000000L.toInt() // 纯黑基底
        val tint = 0xFF806040L.toInt() // 暖墨偏色

        val atZero = TintShadow.tint(base, tint, 0.0)
        assertEquals(base, atZero.argb)
        assertFalse(atZero.clamped)

        val atOne = TintShadow.tint(base, tint, 1.0)
        assertEquals(tint, atOne.argb)
        assertFalse(atOne.clamped)

        val atHalf = TintShadow.tint(base, tint, 0.5)
        assertEquals(64, (atHalf.argb ushr 16) and 0xFF) // R 128/2
        assertEquals(48, (atHalf.argb ushr 8) and 0xFF)  // G 96/2
        assertEquals(32, atHalf.argb and 0xFF)            // B 64/2
        assertFalse(atHalf.clamped)

        // 比例越界钳回端点并留痕：1.4 落 1，-0.2 落 0。
        val high = TintShadow.tint(base, tint, 1.4)
        assertEquals(1.0, high.mixRatio, 1e-12)
        assertEquals(tint, high.argb)
        assertTrue(high.clamped)

        val low = TintShadow.tint(base, tint, -0.2)
        assertEquals(0.0, low.mixRatio, 1e-12)
        assertEquals(base, low.argb)
        assertTrue(low.clamped)
    }
}
