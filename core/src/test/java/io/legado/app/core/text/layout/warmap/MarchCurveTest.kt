package io.legado.app.core.text.layout.warmap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 进军曲线采样单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–④：bow 为 0 退化为直线；采样步长不超过 maxStepPx；
 * maxStepPx ≤0 回落默认标 clamped；超点数上限抽稀标 thinned。
 */
class MarchCurveTest {

    private fun chordSteps(points: List<WarPoint>): List<Double> =
        points.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }

    /** ① bow 为 0：整条曲线退化为直线，点列共线于起终点连线。 */
    @Test
    fun `bow 为零退化为直线`() {
        val sample = MarchCurve.sample(0.0, 0.0, 100.0, 0.0, bowPx = 0.0, maxStepPx = 8.0)

        assertEquals(0.0, sample.points.first().x, 1e-9)
        assertEquals(0.0, sample.points.first().y, 1e-9)
        assertEquals(100.0, sample.points.last().x, 1e-9)
        assertEquals(0.0, sample.points.last().y, 1e-9)
        sample.points.forEach { assertEquals(0.0, it.y, 1e-9) }
        assertFalse(sample.thinned)
        assertFalse(sample.clamped)
    }

    /** ② 采样步长不超过 maxStepPx；有弧时偏离直线，确为弯曲采样。 */
    @Test
    fun `采样步长不超过步长上限`() {
        val step = 10.0
        val sample = MarchCurve.sample(0.0, 0.0, 120.0, 0.0, bowPx = 20.0, maxStepPx = step)

        assertTrue(sample.points.size > 2)
        assertTrue(sample.points.any { it.y != 0.0 })
        chordSteps(sample.points).forEach { len ->
            assertTrue("弦长 $len 超过上限 $step", len <= step + 1e-6)
        }
    }

    /** ③ maxStepPx ≤0：钳回默认步长 8 并标 clamped；步长仍受默认值约束。 */
    @Test
    fun `步长上限非正回落默认并标 clamped`() {
        val sample = MarchCurve.sample(0.0, 0.0, 100.0, 0.0, bowPx = 0.0, maxStepPx = -5.0)

        assertTrue(sample.clamped)
        chordSteps(sample.points).forEach { len ->
            assertTrue("弦长 $len 超过默认上限 8", len <= MarchCurve.DEFAULT_MAX_STEP_PX + 1e-6)
        }
    }

    /** ④ 超点数上限：按弧长等距抽稀，标 thinned，首尾点保留。 */
    @Test
    fun `超点数上限抽稀标 thinned`() {
        val cap = 10
        val sample = MarchCurve.sample(
            fromX = 0.0, fromY = 0.0,
            toX = 200.0, toY = 0.0,
            bowPx = 30.0, maxStepPx = 4.0, maxPoints = cap,
        )

        assertTrue(sample.thinned)
        assertTrue(sample.rawCount > cap)
        assertEquals(cap, sample.points.size)
        assertEquals(0.0, sample.points.first().x, 1e-9)
        assertEquals(200.0, sample.points.last().x, 1e-9)
    }
}
