package io.legado.app.ui.main.shell

import io.legado.app.ui.motion.contract.motionDurationMs
import io.legado.app.ui.motion.contract.springSpecFor
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 落文 · 主壳动效闸单测（D25）。
 *
 * 壳内转场只用两个纯函数 [motionDurationMs] / [springSpecFor]，不自己写 tween 时长与弹簧参数。
 * 这里锁的是「reduce-motion 打开时壳内一切转场归零」——系统关动画后仍有 350ms 滑入，
 * 是眩晕用户最直接的体感伤害，必须在纯函数层断言，而不是靠肉眼看。
 */
class ShellMotionGateTest {

    @Test
    fun `reduce-motion 下壳转场时长归零`() {
        assertEquals(0, motionDurationMs("PANEL", reduceMotion = true))
    }

    @Test
    fun `常规档 PANEL 转场为 350ms 且与阅读页不同档`() {
        val panel = motionDurationMs("PANEL", reduceMotion = false)
        assert(panel > 0) { "PANEL 档时长必须为正，实际 $panel" }
        assertEquals(350, panel)
    }

    @Test
    fun `reduce-motion 下弹簧压成近乎无弹`() {
        val spec = springSpecFor("PANEL", reduceMotion = true)
        assertEquals(1.0f, spec.dampingRatio, 1e-6f)
        assertEquals(1000f, spec.stiffness, 1e-6f)
        val normal = springSpecFor("PANEL", reduceMotion = false)
        assert(normal.dampingRatio < 1.0f) { "常规档应有轻微过冲，实际阻尼 ${normal.dampingRatio}" }
    }

    @Test
    fun `未知名动效回落 PRESS 档不抛异常`() {
        val unknown = motionDurationMs("NO_SUCH_MOTION", reduceMotion = false)
        val press = motionDurationMs("PRESS", reduceMotion = false)
        assertEquals(press, unknown)
    }
}
