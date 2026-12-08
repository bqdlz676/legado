package io.legado.app.core.motiontiming

import io.legado.app.core.motiontiming.spring.SpringGuard
import io.legado.app.core.motiontiming.spring.SpringSettle
import io.legado.app.core.motiontiming.spring.SpringSolver
import io.legado.app.core.motiontiming.spring.SpringSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spring 子包测试：一步方向、dt 夹紧、mass 兜底、settle 双门槛、sanitize 三档夹紧。
 * 仅使用 org.junit.Test 与 org.junit.Assert.*。
 */
class SpringSolverTest {

    private val spec = SpringSpec(stiffness = 100f, damping = 10f, mass = 1f)

    @Test
    fun 一步朝向目标位移() {
        // 当前在 0、目标在 10：下一步位置应向目标靠近且未越过
        val (next, _) = SpringSolver.step(spec, current = 0f, velocity = 0f, target = 10f, dtMs = 16L)
        assertTrue(next > 0f)
        assertTrue(next < 10f)
    }

    @Test
    fun dt夹紧到1与64边界() {
        // dtMs=0 被夹到 1，与 dtMs=1 结果一致
        val a = SpringSolver.step(spec, 2f, 0f, 10f, 0L)
        val b = SpringSolver.step(spec, 2f, 0f, 10f, 1L)
        assertEquals(a.first, b.first, 1e-5f)
        // dtMs=200 被夹到 64，结果仍为有限值、不发散
        val c = SpringSolver.step(spec, 2f, 0f, 10f, 200L)
        assertTrue(c.first.isFinite())
        assertTrue(c.second.isFinite())
    }

    @Test
    fun mass为零兜底默认1() {
        val bad = SpringSpec(stiffness = 100f, damping = 10f, mass = 0f)
        val (next, vel) = SpringSolver.step(bad, 0f, 0f, 10f, dtMs = 16L)
        // 零质量不除零，位置与速度均有限
        assertTrue(next.isFinite())
        assertTrue(vel.isFinite())
    }

    @Test
    fun settle位置速度双门槛() {
        // 位置接近且速度小：已落定
        assertTrue(SpringSettle.isSettled(current = 9.99f, velocity = 0.001f, target = 10f))
        // 位置接近但速度大：仍在晃动，未落定
        assertFalse(SpringSettle.isSettled(current = 9.99f, velocity = 0.5f, target = 10f))
        // 速度小但位置偏：未落定
        assertFalse(SpringSettle.isSettled(current = 9.5f, velocity = 0.001f, target = 10f))
    }

    @Test
    fun sanitize三档上下夹紧() {
        val high = SpringSpec(stiffness = 5000f, damping = 200f, mass = 20f)
        val h = SpringGuard.sanitize(high)
        assertEquals(2000f, h.stiffness, 1e-4f)
        assertEquals(120f, h.damping, 1e-4f)
        assertEquals(10f, h.mass, 1e-4f)

        val low = SpringSpec(stiffness = -5f, damping = 0f, mass = 0.01f)
        val l = SpringGuard.sanitize(low)
        assertEquals(1f, l.stiffness, 1e-4f)
        assertEquals(1f, l.damping, 1e-4f)
        assertEquals(0.1f, l.mass, 1e-4f)
    }
}
