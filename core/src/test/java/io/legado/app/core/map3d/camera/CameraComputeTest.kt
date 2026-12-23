package io.legado.app.core.map3d.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * map3d/camera 纯计算单测（纯 JVM，JUnit4）。
 * 覆盖：缓动端点精确、线性 / smoothstep 中点、进度钳 0..1、取景距离保底、
 * 俯仰上下限夹取、位置边界盒夹取。
 */
class CameraComputeTest {

    private val start = CamPose(0.0, 0.0, 0.0, 0.0, 0.0)
    private val end = CamPose(10.0, 20.0, 30.0, 30.0, 60.0)

    @Test
    fun `ease endpoints exact`() {
        assertEquals(start, CamEase.ease(start, end, 0.0))
        assertEquals(end, CamEase.ease(start, end, 1.0))
    }

    @Test
    fun `ease linear midpoint`() {
        val m = CamEase.ease(start, end, 0.5, EaseCurve.LINEAR)
        assertEquals(5.0, m.x, 1e-9)
        assertEquals(10.0, m.y, 1e-9)
        assertEquals(15.0, m.z, 1e-9)
        assertEquals(15.0, m.pitchDeg, 1e-9)
        assertEquals(30.0, m.yawDeg, 1e-9)
    }

    @Test
    fun `ease progress clamped outside zero one`() {
        assertEquals(start, CamEase.ease(start, end, -1.0))
        assertEquals(end, CamEase.ease(start, end, 2.0))
        assertEquals(start, CamEase.ease(start, end, Double.NaN))
    }

    @Test
    fun `smoothstep endpoints and midpoint`() {
        assertEquals(start, CamEase.ease(start, end, 0.0, EaseCurve.SMOOTHSTEP))
        assertEquals(end, CamEase.ease(start, end, 1.0, EaseCurve.SMOOTHSTEP))
        val m = CamEase.ease(start, end, 0.5, EaseCurve.SMOOTHSTEP)
        assertEquals(5.0, m.x, 1e-9)
        assertTrue(m.pitchDeg > 0.0 && m.pitchDeg < 30.0)
    }

    @Test
    fun `focus keeps requested distance`() {
        val p = CamFocus.frame(0.0, 0.0, 0.0, 30.0, 100.0, 50.0, 0.0)
        assertEquals(30.0, p.pitchDeg, 1e-9)
        assertEquals(50.0, p.y, 1e-9)
        assertTrue(p.z > 86.0 && p.z < 87.0)
    }

    @Test
    fun `focus floors distance at minimum`() {
        val p = CamFocus.frame(0.0, 0.0, 0.0, 30.0, 20.0, 50.0, 0.0)
        assertEquals(25.0, p.y, 1e-9)
        assertTrue(p.z > 43.0 && p.z < 44.0)
    }

    @Test
    fun `clamp pitch respects limits`() {
        assertEquals(30.0, CamClamp.clampPitch(100.0, -30.0, 30.0), 1e-9)
        assertEquals(-30.0, CamClamp.clampPitch(-100.0, -30.0, 30.0), 1e-9)
        assertEquals(-30.0, CamClamp.clampPitch(Double.NaN, -30.0, 30.0), 1e-9)
        assertEquals(0.0, CamClamp.clampPitch(0.0, 30.0, -30.0), 1e-9)
    }

    @Test
    fun `clamp position inside bounds`() {
        val bounds = CamBounds(0.0, 10.0, 0.0, 10.0, 0.0, 10.0)
        val inside = CamClamp.clampPosition(CamPose(3.0, 4.0, 5.0, 10.0, 20.0), bounds)
        assertEquals(3.0, inside.x, 1e-9)
        assertEquals(10.0, inside.pitchDeg, 1e-9)
        val outside = CamClamp.clampPosition(CamPose(100.0, -5.0, 7.0, 0.0, 0.0), bounds)
        assertEquals(10.0, outside.x, 1e-9)
        assertEquals(0.0, outside.y, 1e-9)
        val nan = CamClamp.clampPosition(CamPose(Double.NaN, 1.0, 1.0, 0.0, 0.0), bounds)
        assertEquals(0.0, nan.x, 1e-9)
    }
}
