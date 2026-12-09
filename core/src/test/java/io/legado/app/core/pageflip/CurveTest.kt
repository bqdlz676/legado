package io.legado.app.core.pageflip

import io.legado.app.core.pageflip.curve.FlipCurveGuard
import io.legado.app.core.pageflip.curve.FlipCurvePreset
import io.legado.app.core.pageflip.curve.FlipEase
import io.legado.app.core.pageflip.curve.FlipTNorm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页曲线单测（纯 JVM，只用 org.junit + Assert.*，浮点带容差）。
 *
 * 覆盖口径：三档预设端点 0/1 与零斜率；中段取值；单调性；t 越界钳制；NaN/Inf 兜底；
 * 坏映射回落；越界夹取；档名回查；端点契约回执；同输入确定性。
 */
class CurveTest {

    @Test
    fun `sine preset endpoints and zero slopes`() {
        val ease = FlipCurvePreset.SILK_WAVE.ease
        assertEquals(0.0, ease.map(0.0), 1e-12)
        assertEquals(1.0, ease.map(1.0), 1e-12)
        assertEquals(0.0, ease.slopeAt(0.0), 1e-9)
        assertEquals(0.0, ease.slopeAt(1.0), 1e-9)
    }

    @Test
    fun `cubic preset endpoints and zero slopes`() {
        val ease = FlipCurvePreset.INK_SINK.ease
        assertEquals(0.0, ease.map(0.0), 1e-12)
        assertEquals(1.0, ease.map(1.0), 1e-12)
        assertEquals(0.0, ease.slopeAt(0.0), 1e-9)
        assertEquals(0.0, ease.slopeAt(1.0), 1e-9)
    }

    @Test
    fun `quart preset endpoints and zero slopes`() {
        val ease = FlipCurvePreset.JADE_DROP.ease
        assertEquals(0.0, ease.map(0.0), 1e-12)
        assertEquals(1.0, ease.map(1.0), 1e-12)
        assertEquals(0.0, ease.slopeAt(0.0), 1e-9)
        assertEquals(0.0, ease.slopeAt(1.0), 1e-9)
    }

    @Test
    fun `mid progress sits strictly inside unit range`() {
        FlipCurvePreset.values().forEach { preset ->
            val y = preset.ease.map(0.5)
            assertTrue(y > 0.0)
            assertTrue(y < 1.0)
        }
    }

    @Test
    fun `presets are monotonic non-decreasing`() {
        FlipCurvePreset.values().forEach { preset ->
            var prev = 0.0
            for (i in 1..10) {
                val y = preset.ease.map(i / 10.0)
                assertTrue(y >= prev - 1e-12)
                prev = y
            }
        }
    }

    @Test
    fun `t norm clamps out of range to boundaries`() {
        val hi = FlipTNorm.normalize(1.5)
        assertEquals(1.0, hi.progress, 1e-12)
        assertTrue(hi.clamped)
        assertFalse(hi.illegalFallback)
        val lo = FlipTNorm.normalize(-0.4)
        assertEquals(0.0, lo.progress, 1e-12)
        assertTrue(lo.clamped)
        assertFalse(lo.illegalFallback)
    }

    @Test
    fun `t norm falls back for non-finite values`() {
        val nan = FlipTNorm.normalize(Double.NaN)
        assertEquals(0.0, nan.progress, 1e-12)
        assertTrue(nan.illegalFallback)
        assertFalse(nan.clamped)
        val inf = FlipTNorm.normalize(Double.POSITIVE_INFINITY)
        assertTrue(inf.illegalFallback)
        val negInf = FlipTNorm.normalize(Double.NEGATIVE_INFINITY)
        assertTrue(negInf.illegalFallback)
    }

    @Test
    fun `t norm passes in range through unchanged`() {
        val ok = FlipTNorm.normalize(0.37)
        assertEquals(0.37, ok.progress, 1e-12)
        assertFalse(ok.clamped)
        assertFalse(ok.illegalFallback)
    }

    @Test
    fun `guard falls back when ease returns non finite`() {
        val broken = object : FlipEase {
            override fun map(t: Double): Double = Double.NaN
            override fun slopeAt(t: Double): Double = 0.0
        }
        val result = FlipCurveGuard.evaluate(broken, 0.6)
        assertTrue(result.fallback)
        assertTrue(result.y in 0.0..1.0)
    }

    @Test
    fun `guard clamps ease output outside unit range`() {
        const val OVERSHOOT = 1.8
        val over = object : FlipEase {
            override fun map(t: Double): Double = OVERSHOOT
            override fun slopeAt(t: Double): Double = 0.0
        }
        val result = FlipCurveGuard.evaluate(over, 0.5)
        assertEquals(1.0, result.y, 1e-12)
        assertTrue(result.clamped)
        assertFalse(result.fallback)
    }

    @Test
    fun `preset by label resolves known and falls back to silk wave`() {
        assertEquals(FlipCurvePreset.INK_SINK, FlipCurvePreset.byLabel("墨沉"))
        assertEquals(FlipCurvePreset.SILK_WAVE, FlipCurvePreset.byLabel("不存在的档"))
    }

    @Test
    fun `endpoint report passes for every preset`() {
        FlipCurvePreset.values().forEach { preset ->
            val report = FlipCurveGuard.endpoints(preset.ease)
            assertTrue(report.startZero)
            assertTrue(report.endZero)
            assertTrue(report.finiteAtEnds)
        }
    }

    @Test
    fun `evaluation is deterministic for same input`() {
        val ease = FlipCurvePreset.JADE_DROP.ease
        val a = FlipCurveGuard.evaluate(ease, 0.42)
        val b = FlipCurveGuard.evaluate(ease, 0.42)
        assertEquals(a.y, b.y, 1e-12)
        assertEquals(a.clamped, b.clamped)
        assertEquals(a.fallback, b.fallback)
    }
}
