package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln

/**
 * 沙盘相机手感层单测（GOTY 口径）：惯性停稳、帧率无关、打断、弹簧转场、对数缩放。
 *
 * 为什么这些断言必须存在：手感是"看不见的规格"——没有数值断言，任何人都可以在下一次
 * 改动里把 τ 从 0.22 改成 0.8 而没人发现，等到用户上手才觉得"怎么像拖着一袋水泥"。
 */
class CameraRigMotionTest {

    private fun rig() = CameraRig(focus = LatLng(33.5, 117.2))

    @Test
    fun `松手惯性 1点2秒内停稳且总位移符合指数积分`() {
        val r = rig()
        r.flingRotate(180.0, 0.0)
        assertTrue(r.isSettling)
        var t = 0.0
        while (r.isSettling && t < 3.0) {
            r.update(1.0 / 60.0)
            t += 1.0 / 60.0
        }
        assertTrue("应在 1.2s 内停稳，实际 $t", t <= 1.2)
        // 指数积分总位移 = v·τ = 180 × 0.22 ≈ 39.6°，停稳阈值只吃掉最后 1.2°/s 的尾巴。
        assertEquals(39.6, r.yawDeg, 1.2)
    }

    @Test
    fun `惯性帧率无关 60fps 与 144fps 终值一致`() {
        val a = rig()
        val b = rig()
        a.flingRotate(240.0, -90.0)
        b.flingRotate(240.0, -90.0)
        repeat(120) { a.update(1.0 / 60.0) }
        repeat(288) { b.update(1.0 / 144.0) }
        assertTrue("yaw 应帧率无关", abs(a.yawDeg - b.yawDeg) < 0.1)
        assertTrue("tilt 应帧率无关", abs(a.tiltDeg - b.tiltDeg) < 0.1)
    }

    @Test
    fun `按下即打断 cancelMotion 后立刻静止`() {
        val r = rig()
        r.flingRotate(300.0, 120.0)
        val yawBefore = r.yawDeg
        r.cancelMotion()
        assertFalse(r.isSettling)
        r.update(1.0 / 60.0)
        assertEquals(yawBefore, r.yawDeg, 1e-9)
    }

    @Test
    fun `双击重置走弹簧 收敛到默认且不瞬移`() {
        val r = rig()
        r.rotateBy(200.0, 30.0)
        r.pinchZoom(1.6)
        r.resetAnimated()
        assertTrue(r.isSettling)
        r.update(1.0 / 60.0)
        assertTrue("第一帧不应直接落到终点", abs(r.yawDeg - CameraRig.DEFAULT_YAW_DEG) > 1.0)
        var t = 0.0
        while (r.isSettling && t < 2.0) {
            r.update(1.0 / 60.0)
            t += 1.0 / 60.0
        }
        assertTrue("应在 1.0s 内落定，实际 $t", t <= 1.0)
        assertEquals(0.0, r.yawDeg, 0.05)
        assertEquals(CameraRig.DEFAULT_TILT_DEG, r.tiltDeg, 0.05)
        assertEquals(CameraRig.DEFAULT_DISTANCE, r.distance, 0.5)
    }

    @Test
    fun `缩放惯性在对数空间滑行 位移比可预测`() {
        val r = rig()
        r.flingZoom(1.0)
        var t = 0.0
        while (r.isSettling && t < 2.0) {
            r.update(1.0 / 60.0)
            t += 1.0 / 60.0
        }
        // 理论 ln(d/300) = 1.0 × 0.18 = 0.18；停稳阈值吃掉一点尾巴，容差 0.02。
        assertEquals(0.18, ln(r.distance / CameraRig.DEFAULT_DISTANCE), 0.02)
    }

    @Test
    fun `旋转不绕远路 359 度回 0 度走最短方向`() {
        val r = rig()
        r.rotateBy(359.0, 0.0)
        r.resetAnimated()
        var t = 0.0
        var tookLongWay = false
        while (r.isSettling && t < 2.0) {
            r.update(1.0 / 60.0)
            t += 1.0 / 60.0
            // 走最短方向时读数只会 359→360(归一为 0)；若反向绕，必落在 180~350 区间。
            if (r.yawDeg in 180.0..350.0) tookLongWay = true
        }
        assertEquals(0.0, r.yawDeg, 0.05)
        assertFalse("应从 359 直接过缝到 0，不应反向绕大圈", tookLongWay)
    }

    @Test
    fun `捏开手指是放大 距离取倒数`() {
        val r = rig()
        val d0 = r.distance
        r.onPinchGesture(2.0f)
        assertEquals(d0 / 2.0, r.distance, 1e-6)
        r.onPinchGesture(0.5f)
        assertEquals(d0, r.distance, 1e-6)
        // 非法输入不改变距离。
        r.onPinchGesture(0f)
        assertEquals(d0, r.distance, 1e-6)
    }
}
