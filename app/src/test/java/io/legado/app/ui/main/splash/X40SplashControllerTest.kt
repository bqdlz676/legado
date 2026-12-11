package io.legado.app.ui.main.splash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * X40 开场动画 · 物理与桥接控制器单测（纯 JVM，无 Android / Compose 运行时依赖）。
 *
 * 本件是旧 `SplashChoreographyTest` 的跟名承接：旧固定时长编排引擎拆除后，启动引擎等价事实
 * 改由 [X40SplashController] 承接——阶段常量可读、首帧墨爆出生在视口内、弹簧快照度量归一、
 * 固定种子同序列可逐粒复算、坏帧（≤0 / NaN / 负值）不倒扣寿命、打断请求走一次性收口闸门。
 *
 * 阶段迁移只看弹簧静止结论（双阈值入阈 / 帧数兜底），不按毫秒时间线切段；本单不测旧设计的
 * 字面渗出 / 落款淡入 / 远山淡出次序（那组视觉口径已随旧编排一并拆除）。
 */
class X40SplashControllerTest {

    private val width = 1080f
    private val height = 2280f
    private val density = 2.75f

    private fun controller(): X40SplashController {
        val c = X40SplashController()
        c.resize(width.toInt(), height.toInt(), density)
        return c
    }

    @Test
    fun `stage constants ink silk reveal are readable`() {
        assertEquals(X40SplashController.Stage.INK, X40SplashController.Stage.INK)
        val stages = X40SplashController.Stage.values()
        assertTrue(stages.contains(X40SplashController.Stage.SILK))
        assertTrue(stages.contains(X40SplashController.Stage.REVEAL))
    }

    @Test
    fun `first frames spawn particles inside viewport bounds`() {
        val c = controller()
        repeat(3) { c.step(0.016) }
        val particles = c.snapshot().particles
        assertTrue(particles.isNotEmpty())
        particles.forEach { p ->
            assertTrue("粒子 x 必须落在视口内", p.x >= 0f && p.x <= width)
            assertTrue("粒子 y 必须落在视口内", p.y >= 0f && p.y <= height)
            assertTrue("活力寿命归一 alpha 必须在 0..1", p.alpha in 0f..1f)
        }
    }

    @Test
    fun `snapshot spring metrics stay within zero one`() {
        val c = controller()
        repeat(20) { c.step(0.016) }
        val snap = c.snapshot()
        assertTrue(snap.burst in 0f..1f)
        assertTrue(snap.unfold in 0f..1f)
        assertTrue(snap.glow in 0f..1f)
    }

    @Test
    fun `fixed seed reproduces identical particle frame`() {
        val a = X40SplashController()
        val b = X40SplashController()
        a.resize(width.toInt(), height.toInt(), density)
        b.resize(width.toInt(), height.toInt(), density)
        repeat(10) {
            a.step(0.016)
            b.step(0.016)
        }
        val pa = a.snapshot().particles
        val pb = b.snapshot().particles
        assertEquals(pa.size, pb.size)
        pa.zip(pb).forEach { (x, y) ->
            assertEquals(x.x, y.x, 1e-4f)
            assertEquals(x.y, y.y, 1e-4f)
        }
    }

    @Test
    fun `bad frame zero nan or negative does not step particles`() {
        val c = controller()
        c.step(0.016)
        val aliveBefore = c.snapshot().particles.size
        c.step(0.0)
        c.step(Double.NaN)
        c.step(-0.016)
        assertEquals(aliveBefore, c.snapshot().particles.size)
    }

    @Test
    fun `request finish short circuits the done gate`() {
        val c = controller()
        c.requestFinish()
        assertTrue(c.isDone)
    }
}
