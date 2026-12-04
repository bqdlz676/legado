package io.legado.app.core.text.layout.transition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缓动曲线单测：EASE_OUT 单调与端点、OVERSHOOT 过冲与触顶钳制、t 越界钳制。纯 JVM 夹具。
 */
class EasingTest {

    // ⑥ EASE_OUT 单调不减，端点精确 0 / 1。
    @Test
    fun `easeOut monotone nondecreasing with endpoints zero and one`() {
        assertEquals(0.0, Easing.ease(Easing.EASE_OUT, 0.0).value, 1e-12)
        assertEquals(1.0, Easing.ease(Easing.EASE_OUT, 1.0).value, 1e-12)

        var prev = 0.0
        for (i in 0..100) {
            val v = Easing.ease(Easing.EASE_OUT, i / 100.0).value
            assertTrue(v >= prev - 1e-12)
            prev = v
        }
    }

    // ⑦ OVERSHOOT 中段超出 1；默认上界 1.2 内；收紧 ceiling 时触顶钳住并标 clamped。
    @Test
    fun `overshoot exceeds one but stays under ceiling and clamps when tight`() {
        val samples = (0..100).map { Easing.ease(Easing.OVERSHOOT, it / 100.0) }
        assertTrue(samples.any { it.value > 1.0 })
        assertTrue(samples.all { it.value <= Easing.OVERSHOOT_CEILING + 1e-12 })

        val tight = Easing.ease(Easing.OVERSHOOT, 0.5, ceiling = 1.05)
        assertEquals(1.05, tight.value, 1e-12)
        assertTrue(tight.clamped)
    }

    // ⑧ t 越界钳入 0..1 并标 clamped；非有限值按 0 收口；区间内不标。
    @Test
    fun `t out of range clamped and flagged`() {
        val below = Easing.ease(Easing.LINEAR, -0.3)
        assertTrue(below.clamped)
        assertEquals(0.0, below.value, 1e-12)

        val above = Easing.ease(Easing.LINEAR, 1.4)
        assertTrue(above.clamped)
        assertEquals(1.0, above.value, 1e-12)

        val nan = Easing.ease(Easing.EASE_OUT, Double.NaN)
        assertTrue(nan.clamped)
        assertEquals(0.0, nan.value, 1e-12)

        val inside = Easing.ease(Easing.LINEAR, 0.5)
        assertFalse(inside.clamped)
    }
}
