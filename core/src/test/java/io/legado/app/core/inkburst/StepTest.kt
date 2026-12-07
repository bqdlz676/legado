package io.legado.app.core.inkburst

import io.legado.app.core.inkburst.step.BurstParticle
import io.legado.app.core.inkburst.step.EulerIntegrator
import io.legado.app.core.inkburst.step.Recycler
import io.legado.app.core.inkburst.step.StepSpec
import kotlin.math.exp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * step 子包单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 * 覆盖：坏帧不推进、欧拉位移、解析阻力衰减、重力叠加、寿命扣减与归零、年龄累加、
 * 到期判定、回收分拣保序、空批回收、全到期清出、零阻力不衰减、规格非法入参抛错。
 */
class StepTest {

    private fun spec(drag: Double = 0.5, gravity: Double = 0.0) =
        StepSpec(drag = drag, gravity = gravity, minLifeMs = 1000L, maxLifeMs = 1000L)

    private fun particle(lifeMs: Long = 500L, ageMs: Long = 10L) =
        BurstParticle(id = 0, x = 10.0, y = 20.0, vx = 50.0, vy = 0.0, lifeMs = lifeMs, ageMs = ageMs)

    @Test
    fun `non positive dt frame returns particle unchanged`() {
        val p = particle()
        val zero = EulerIntegrator.integrate(p, spec(), dtMs = 0L)
        val neg = EulerIntegrator.integrate(p, spec(), dtMs = -5L)
        assertEquals(p.x, zero.x, 1e-12)
        assertEquals(p.vx, zero.vx, 1e-12)
        assertEquals(p.lifeMs, zero.lifeMs)
        assertEquals(p.x, neg.x, 1e-12)
        assertEquals(p.lifeMs, neg.lifeMs)
    }

    @Test
    fun `euler position advances by old velocity times dt`() {
        val n = EulerIntegrator.integrate(particle(), spec(drag = 0.0), dtMs = 100L)
        // x = 10 + 50 × 0.1 = 15
        assertEquals(15.0, n.x, 1e-9)
        assertEquals(20.0, n.y, 1e-9)
    }

    @Test
    fun `drag decays velocity by closed form exp`() {
        val n = EulerIntegrator.integrate(particle(), spec(drag = 2.0), dtMs = 100L)
        val expected = 50.0 * exp(-2.0 * 0.1)
        assertEquals(expected, n.vx, 1e-9)
    }

    @Test
    fun `gravity adds vertical velocity`() {
        val n = EulerIntegrator.integrate(particle(), spec(drag = 0.0, gravity = 100.0), dtMs = 100L)
        // vy = 0 × 1 + 100 × 0.1 = 10
        assertEquals(10.0, n.vy, 1e-9)
    }

    @Test
    fun `life decreases by dt and age accumulates`() {
        val n = EulerIntegrator.integrate(particle(lifeMs = 500, ageMs = 10), spec(), dtMs = 100L)
        assertEquals(400L, n.lifeMs)
        assertEquals(110L, n.ageMs)
    }

    @Test
    fun `life floors at zero and never goes negative`() {
        val n = EulerIntegrator.integrate(particle(lifeMs = 50), spec(), dtMs = 1000L)
        assertEquals(0L, n.lifeMs)
        assertTrue(n.isExpired)
    }

    @Test
    fun `fresh particle is not expired`() {
        assertFalse(particle(lifeMs = 500).isExpired)
    }

    @Test
    fun `recycler splits alive and expired preserving order`() {
        val items = listOf(
            BurstParticle(1, 0.0, 0.0, 1.0, 1.0, 300L, 0L),
            BurstParticle(2, 0.0, 0.0, 1.0, 1.0, 0L, 0L),
            BurstParticle(3, 0.0, 0.0, 1.0, 1.0, 120L, 0L),
        )
        val r = Recycler.recycle(items)
        assertEquals(2, r.alive.size)
        assertEquals(listOf(2), r.recycledIds)
        assertEquals(3, r.total)
        assertEquals(1, r.alive.first().id)
    }

    @Test
    fun `empty batch recycles to empty result`() {
        val r = Recycler.recycle(emptyList())
        assertTrue(r.alive.isEmpty())
        assertTrue(r.recycledIds.isEmpty())
        assertEquals(0, r.total)
    }

    @Test
    fun `all expired leaves alive list empty`() {
        val items = listOf(
            BurstParticle(7, 0.0, 0.0, 1.0, 1.0, 0L, 0L),
            BurstParticle(8, 0.0, 0.0, 1.0, 1.0, -3L, 0L),
        )
        val r = Recycler.recycle(items)
        assertTrue(r.alive.isEmpty())
        assertEquals(listOf(7, 8), r.recycledIds)
    }

    @Test
    fun `zero drag keeps horizontal speed`() {
        val n = EulerIntegrator.integrate(particle(), spec(drag = 0.0), dtMs = 100L)
        assertEquals(50.0, n.vx, 1e-12)
    }

    @Test
    fun `bad frame does not deduct life`() {
        val n = EulerIntegrator.integrate(particle(lifeMs = 500), spec(), dtMs = 0L)
        assertEquals(500L, n.lifeMs)
    }

    @Test
    fun `spec rejects negative drag`() {
        assertThrows(IllegalArgumentException::class.java) {
            StepSpec(drag = -0.1, gravity = 0.0, minLifeMs = 100L, maxLifeMs = 1000L)
        }
    }

    @Test
    fun `spec rejects reversed life range`() {
        assertThrows(IllegalArgumentException::class.java) {
            StepSpec(drag = 0.0, gravity = 0.0, minLifeMs = 900L, maxLifeMs = 100L)
        }
    }
}
