package io.legado.app.core.motion.curve

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缓动曲线层单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：端点求值；线性恒等；标准 / 入场 / 出场单调；非单调曲线被检出；控制点越界夹取；
 * 非有限输入回落线性；缓存采样与确定性；六条预设标签；越界 t 夹回端点。断言均给具体值或区间。
 */
class CurveMotionTest {

    @Test
    fun `evaluate anchors at zero and one`() {
        val curve = EasePreset.STANDARD.curve
        assertEquals(0.0, curve.evaluate(0.0), 1e-9)
        assertEquals(1.0, curve.evaluate(1.0), 1e-9)
    }

    @Test
    fun `linear curve evaluates identity`() {
        assertEquals(0.5, EaseCurve.LINEAR.evaluate(0.5), 1e-9)
        assertEquals(0.25, EaseCurve.LINEAR.evaluate(0.25), 1e-9)
    }

    @Test
    fun `standard enter exit curves are monotonic`() {
        assertTrue(EasePreset.STANDARD.curve.isMonotonic())
        assertTrue(EasePreset.ENTER.curve.isMonotonic())
        assertTrue(EasePreset.EXIT.curve.isMonotonic())
    }

    @Test
    fun `emphasize and slow stop curves are monotonic`() {
        assertTrue(EasePreset.EMPHASIZE.curve.isMonotonic())
        assertTrue(EasePreset.SLOW_STOP.curve.isMonotonic())
    }

    @Test
    fun `non monotonic curve is detected`() {
        // y 先冲高再回落：采样序列递减，单调校验应判 false。
        val curve = EaseCurve(x1 = 0.0, y1 = 1.0, x2 = 1.0, y2 = -1.0)
        assertFalse(curve.isMonotonic())
    }

    @Test
    fun `guard clamps out of range control points`() {
        val result = CurveGuard.sanitize(x1 = 1.5, y1 = -0.4, x2 = 0.2, y2 = 1.0)
        assertTrue(result.clamped)
        assertFalse(result.linearFallback)
        assertEquals(1.0, result.curve.x1, 1e-9)
        assertEquals(0.0, result.curve.y1, 1e-9)
    }

    @Test
    fun `guard falls back to linear on non finite input`() {
        val result = CurveGuard.sanitize(x1 = Double.NaN, y1 = 0.0, x2 = 0.2, y2 = 1.0)
        assertTrue(result.linearFallback)
        assertFalse(result.clamped)
        assertEquals(0.5, result.curve.evaluate(0.5), 1e-9)
    }

    @Test
    fun `cache matches source curve at mid sample`() {
        val curve = EasePreset.STANDARD.curve
        val cache = CurveCache.wrap(curve, samples = 24)
        assertEquals(curve.evaluate(0.5), cache.evaluate(0.5), 1e-3)
        assertEquals(curve.evaluate(0.25), cache.evaluate(0.25), 1e-3)
    }

    @Test
    fun `cache evaluation is deterministic`() {
        val cache = CurveCache.wrap(EasePreset.STANDARD.curve, samples = 16)
        val first = cache.evaluate(0.7)
        val second = cache.evaluate(0.7)
        assertEquals(first, second, 1e-12)
    }

    @Test
    fun `six presets carry distinct labels`() {
        val labels = EasePreset.values().map { it.label }
        assertEquals(6, labels.size)
        assertEquals(6, labels.distinct().size)
        assertTrue(EasePreset.values().all { it.usage.isNotBlank() })
    }

    @Test
    fun `evaluate clamps t outside unit range`() {
        val curve = EasePreset.STANDARD.curve
        assertEquals(0.0, curve.evaluate(-0.5), 1e-9)
        assertEquals(1.0, curve.evaluate(1.5), 1e-9)
        assertEquals(0.0, curve.evaluate(Double.NaN), 1e-9)
    }

    @Test
    fun `guard keeps in range inputs untouched`() {
        val result = CurveGuard.sanitize(0.4, 0.0, 0.2, 1.0)
        assertFalse(result.clamped)
        assertFalse(result.linearFallback)
        assertEquals(0.4, result.curve.x1, 1e-9)
    }
}
