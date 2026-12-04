package io.legado.app.core.text.layout.inkpath

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [Spline] 贝塞尔拟合一单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖写码单 ⑧ 点数 <3 退化为直线标 linear；⑨ 控制点越界钳回包围盒外扩范围标 clamped。
 */
class SplineTest {

    private fun clean(x: Float, y: Float, tMs: Long = 0L, pressure: Float = 0.5f) =
        CleanSample(x = x, y = y, tMs = tMs, pressure = pressure, pressureClamped = false, timeFixed = false)

    /** ⑧ 两点无前后邻居可取，退化为直线段，控制点落线段中点；改坏退化分支会让两点笔出曲线。 */
    @Test
    fun fewerThanThreePointsDegradeToLinear() {
        val points = listOf(clean(0f, 0f), clean(10f, 10f))
        val out = Spline.spline(points)
        assertEquals(1, out.linear)
        assertEquals(1, out.segments.size)
        val segment = out.segments[0]
        assertEquals(5f, segment.cp.x, 1e-6f)
        assertEquals(5f, segment.cp.y, 1e-6f)
    }

    /**
     * ⑨ 控制点被邻居拉到包围盒外，钳回外扩范围内并标 clamped。
     * 段 i=1：p0=(0,0)、p2=(10,0)，邻居均为 (-50,0)，中点 cp=(-50,0)；
     * 包围盒 x∈[0,10]，外扩 0.5×10=5，左界 -5，-50 钳到 -5。
     */
    @Test
    fun outOfBoxControlIsClamped() {
        val points = listOf(clean(-50f, 0f), clean(0f, 0f), clean(10f, 0f), clean(-50f, 0f))
        val out = Spline.spline(points)
        assertEquals(1, out.clamped)
        val segment = out.segments[1]
        assertEquals(-5f, segment.cp.x, 1e-6f)
        assertEquals(0f, segment.cp.y, 1e-6f)
    }
}
