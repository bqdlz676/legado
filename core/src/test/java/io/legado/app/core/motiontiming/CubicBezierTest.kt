package io.legado.app.core.motiontiming

import io.legado.app.core.motiontiming.curve.CubicBezier
import io.legado.app.core.motiontiming.curve.CurveGuard
import io.legado.app.core.motiontiming.curve.CurvePreset
import io.legado.app.core.motiontiming.curve.CurvePresetResolver
import io.legado.app.core.motiontiming.curve.EasingCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * curve 子包测试：夹紧、单调、端点、零时长、进度夹值、控制点规整。
 * 仅使用 org.junit.Test 与 org.junit.Assert.*。
 */
class CubicBezierTest {

    @Test
    fun t两端夹紧到01() {
        // t=-0.5 夹到 0：端点值应等于曲线 t=0 的 y
        val v0 = CubicBezier.eval(-0.5f, 0.2f, 0f, 0f, 1f)
        assertEquals(0f, v0, 1e-4f)
        // t=1.5 夹到 1：端点值应等于曲线 t=1 的 y
        val v1 = CubicBezier.eval(1.5f, 0.2f, 0f, 0f, 1f)
        assertEquals(1f, v1, 1e-4f)
    }

    @Test
    fun 标准曲线中点单调且介于01() {
        val mid = CurvePresetResolver.eval(CurvePreset.STANDARD, 0.5f)
        // 标准曲线中点在 0..1 之间，不越界
        assertTrue(mid > 0f && mid < 1f)
        val before = CurvePresetResolver.eval(CurvePreset.STANDARD, 0.3f)
        val after = CurvePresetResolver.eval(CurvePreset.STANDARD, 0.7f)
        // 单调递增：后段进度必须大于前段
        assertTrue(after > before)
    }

    @Test
    fun 四预设端点为01() {
        for (p in CurvePreset.values()) {
            assertEquals(0f, CurvePresetResolver.eval(p, 0f), 1e-4f)
            assertEquals(1f, CurvePresetResolver.eval(p, 1f), 1e-4f)
        }
    }

    @Test
    fun 零负时长曲线回1() {
        val zero = EasingCurve(CurvePreset.STANDARD, 0L)
        assertEquals(1f, zero.progressAt(50L), 1e-4f)
        val negative = EasingCurve(CurvePreset.DECELERATE, -10L)
        assertEquals(1f, negative.progressAt(0L), 1e-4f)
    }

    @Test
    fun progressAt夹紧01() {
        val c = EasingCurve(CurvePreset.ACCELERATE, 200L)
        // 负流逝时长回 0f
        assertEquals(0f, c.progressAt(-30L), 1e-4f)
        // 超终点时长回 1f
        assertEquals(1f, c.progressAt(300L), 1e-4f)
    }

    @Test
    fun 控制点x夹紧y原样保留() {
        val clamped = CurveGuard.clampControl(1.5f, -2f, -0.4f, 2.5f)
        // x1 从 1.5 夹到 1f
        assertEquals(1f, clamped[0], 1e-4f)
        // y1=-2f 原样保留，不被夹紧
        assertEquals(-2f, clamped[1], 1e-4f)
        // x2 从 -0.4 夹到 0f
        assertEquals(0f, clamped[2], 1e-4f)
        // y2=2.5f 原样保留
        assertEquals(2.5f, clamped[3], 1e-4f)
    }
}
