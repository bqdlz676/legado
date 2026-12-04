package io.legado.app.core.text.layout.bleed2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 洇散参数单测：负半径钳零、铺展越界钳回、色相非有限归零、合法参数原样通过。
 * 纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class BleedTest {

    // ① radiusPx <0 判 invalid：钳 0 并标 clamped；非有限同样兜底。
    @Test
    fun `negative radius clamped to zero and flagged`() {
        val negative = Bleed.create(radiusPx = -3.0, spread = 0.5, hueShift = 0.0)
        assertEquals(0.0, negative.radiusPx, 1e-9)
        assertTrue(negative.invalid)
        assertTrue(negative.clamped)

        val nan = Bleed.create(radiusPx = Double.NaN, spread = 0.5, hueShift = 0.0)
        assertEquals(0.0, nan.radiusPx, 1e-9)
        assertTrue(nan.invalid)
        assertTrue(nan.clamped)
    }

    // ② spread 越 [0,1] 钳回区间，标 invalid / clamped；合法铺展不标。
    @Test
    fun `spread out of range clamped and flagged`() {
        val tooBig = Bleed.create(radiusPx = 5.0, spread = 1.5, hueShift = 0.0)
        assertEquals(1.0, tooBig.spread, 1e-9)
        assertTrue(tooBig.invalid)
        assertTrue(tooBig.clamped)

        val tooSmall = Bleed.create(radiusPx = 5.0, spread = -0.2, hueShift = 0.0)
        assertEquals(0.0, tooSmall.spread, 1e-9)
        assertTrue(tooSmall.invalid)
        assertTrue(tooSmall.clamped)

        val normal = Bleed.create(radiusPx = 5.0, spread = 0.5, hueShift = 0.0)
        assertFalse(normal.clamped)
        assertFalse(normal.invalid)
    }

    // ③ hueShift 非有限归 0，标 invalid / clamped；有限色相原样保留。
    @Test
    fun `non finite hue shift reset to zero and flagged`() {
        val nan = Bleed.create(radiusPx = 5.0, spread = 0.5, hueShift = Double.NaN)
        assertEquals(0.0, nan.hueShift, 1e-9)
        assertTrue(nan.invalid)
        assertTrue(nan.clamped)

        val inf = Bleed.create(radiusPx = 5.0, spread = 0.5, hueShift = Double.POSITIVE_INFINITY)
        assertEquals(0.0, inf.hueShift, 1e-9)
        assertTrue(inf.invalid)
        assertTrue(inf.clamped)

        val normal = Bleed.create(radiusPx = 5.0, spread = 0.5, hueShift = 12.5)
        assertEquals(12.5, normal.hueShift, 1e-9)
        assertFalse(normal.invalid)
    }
}
