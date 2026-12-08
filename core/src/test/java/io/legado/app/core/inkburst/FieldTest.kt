package io.legado.app.core.inkburst

import io.legado.app.core.inkburst.field.FieldHost
import io.legado.app.core.inkburst.field.RectBounds
import io.legado.app.core.inkburst.field.Repulsion
import io.legado.app.core.inkburst.field.SoftBounds
import io.legado.app.core.inkburst.field.WindField
import io.legado.app.core.inkburst.step.BurstParticle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * field 子包单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 * 覆盖：风场确定性与基准风、阵风随时间变化、近邻互斥对称推开、半径外无增量、
 * 零距离退化不抛错、非正半径空表、左右壁夹回与反向、零恢复系数贴墙、
 * 内部粒子原样、Host 空批与不出界、边界矩形反向抛错、增量按 id 升序。
 */
class FieldTest {

    private fun bounds() = RectBounds(minX = 0.0, minY = 0.0, maxX = 100.0, maxY = 100.0)

    private fun particle(id: Int, x: Double, y: Double, vx: Double = 0.0, vy: Double = 0.0) =
        BurstParticle(id = id, x = x, y = y, vx = vx, vy = vy, lifeMs = 500L, ageMs = 0L)

    @Test
    fun `wind field replays same vector at same point and time`() {
        val w = WindField(baseWx = 10.0, baseWy = 4.0, gustAmp = 6.0, gustFreq = 2.0, phase = 0.5)
        val a = w.at(x = 12.0, y = 3.0, tMs = 1000L)
        val b = w.at(x = 12.0, y = 3.0, tMs = 1000L)
        assertEquals(a.wx, b.wx, 1e-12)
        assertEquals(a.wy, b.wy, 1e-12)
    }

    @Test
    fun `calm gust zero keeps base wind`() {
        val w = WindField(baseWx = 10.0, baseWy = 5.0, gustAmp = 0.0, gustFreq = 2.0, phase = 0.0)
        val v = w.at(0.0, 0.0, tMs = 0L)
        assertEquals(10.0, v.wx, 1e-12)
        assertEquals(5.0, v.wy, 1e-12)
    }

    @Test
    fun `gust vector shifts with elapsed time`() {
        val w = WindField(baseWx = 0.0, baseWy = 0.0, gustAmp = 20.0, gustFreq = 2.0, phase = 0.0)
        val early = w.at(0.0, 0.0, tMs = 0L)
        val late = w.at(0.0, 0.0, tMs = 5000L)
        assertTrue(kotlin.math.abs(early.wx - late.wx) > 1e-9)
    }

    @Test
    fun `repulsion pushes close pair apart symmetrically`() {
        val items = listOf(particle(1, 0.0, 0.0), particle(2, 1.0, 0.0))
        val deltas = Repulsion.compute(items, radius = 10.0, strength = 1.0)
        val d1 = deltas.first { it.id == 1 }
        val d2 = deltas.first { it.id == 2 }
        assertTrue(d1.dx < 0.0)
        assertTrue(d2.dx > 0.0)
    }

    @Test
    fun `pair beyond radius carries no repulsion`() {
        val items = listOf(particle(1, 0.0, 0.0), particle(2, 30.0, 0.0))
        val deltas = Repulsion.compute(items, radius = 10.0, strength = 1.0)
        for (d in deltas) {
            assertTrue(kotlin.math.abs(d.dx) < 1e-9)
            assertTrue(kotlin.math.abs(d.dy) < 1e-9)
        }
    }

    @Test
    fun `zero distance pair does not throw and keeps both ids`() {
        val items = listOf(particle(1, 0.0, 0.0), particle(2, 0.0, 0.0))
        val deltas = Repulsion.compute(items, radius = 10.0, strength = 0.8)
        assertEquals(2, deltas.size)
        assertTrue(deltas.any { it.id == 1 })
        assertTrue(deltas.any { it.id == 2 })
    }

    @Test
    fun `pair at exact radius boundary carries no repulsion`() {
        // 红点：边界写成严格大于，恰在半径 10.0 上的近邻被误算排斥。
        val items = listOf(particle(1, 0.0, 0.0), particle(2, 10.0, 0.0))
        val deltas = Repulsion.compute(items, radius = 10.0, strength = 1.0)
        for (d in deltas) {
            assertTrue(kotlin.math.abs(d.dx) < 1e-9)
            assertTrue(kotlin.math.abs(d.dy) < 1e-9)
        }
    }

    @Test
    fun `non positive radius returns empty deltas`() {
        val items = listOf(particle(1, 0.0, 0.0), particle(2, 1.0, 0.0))
        assertTrue(Repulsion.compute(items, radius = 0.0, strength = 1.0).isEmpty())
        assertTrue(Repulsion.compute(items, radius = -2.0, strength = 1.0).isEmpty())
    }

    @Test
    fun `left wall clamps position and reflects velocity`() {
        val p = particle(1, x = -5.0, y = 50.0, vx = 10.0)
        val r = SoftBounds.bounce(p, bounds(), restitution = 0.8)
        assertEquals(0.0, r.particle.x, 1e-12)
        assertEquals(-8.0, r.particle.vx, 1e-9)
        assertTrue(r.bounced)
        assertEquals("x", r.hitAxis)
    }

    @Test
    fun `right wall clamps position and reflects velocity`() {
        val p = particle(1, x = 105.0, y = 50.0, vx = -10.0)
        val r = SoftBounds.bounce(p, bounds(), restitution = 1.0)
        assertEquals(100.0, r.particle.x, 1e-12)
        assertEquals(10.0, r.particle.vx, 1e-9)
    }

    @Test
    fun `zero restitution sticks to wall with no rebound speed`() {
        val p = particle(1, x = -5.0, y = 50.0, vx = 10.0)
        val r = SoftBounds.bounce(p, bounds(), restitution = 0.0)
        assertTrue(kotlin.math.abs(r.particle.vx) < 1e-9)
    }

    @Test
    fun `particle inside bounds stays untouched`() {
        val p = particle(1, x = 40.0, y = 60.0, vx = 3.0, vy = -2.0)
        val r = SoftBounds.bounce(p, bounds(), restitution = 0.8)
        assertFalse(r.bounced)
        assertEquals("", r.hitAxis)
        assertEquals(40.0, r.particle.x, 1e-12)
    }

    @Test
    fun `host empty batch returns empty list`() {
        val host = FieldHost(bounds(), WindField(0.0, 0.0, 0.0, 1.0, 0.0), 5.0, 0.5, 0.8)
        assertTrue(host.apply(emptyList(), tMs = 0L, dtMs = 16L).isEmpty())
    }

    @Test
    fun `host keeps every particle inside bounds`() {
        val wind = WindField(0.0, 0.0, 0.0, 1.0, 0.0)
        val host = FieldHost(bounds(), wind, repelRadius = 5.0, repelStrength = 0.5, restitution = 0.8)
        val items = listOf(particle(1, 10.0, 20.0), particle(2, 80.0, 70.0))
        val out = host.apply(items, tMs = 0L, dtMs = 16L)
        assertEquals(2, out.size)
        for (p in out) {
            assertTrue(p.x >= 0.0 && p.x <= 100.0)
            assertTrue(p.y >= 0.0 && p.y <= 100.0)
        }
    }

    @Test
    fun `inverted bounds rectangle rejects`() {
        assertThrows(IllegalArgumentException::class.java) {
            RectBounds(minX = 100.0, minY = 0.0, maxX = 0.0, maxY = 100.0)
        }
    }

    @Test
    fun `repulsion deltas are sorted by id`() {
        val items = listOf(particle(3, 0.0, 0.0), particle(1, 1.0, 0.0), particle(2, 2.0, 0.0))
        val deltas = Repulsion.compute(items, radius = 10.0, strength = 1.0)
        assertEquals(listOf(1, 2, 3), deltas.map { it.id })
    }
}
