package io.legado.app.core.inkburst

import io.legado.app.core.inkburst.emit.EmitParticle
import io.legado.app.core.inkburst.emit.Emitter
import io.legado.app.core.inkburst.emit.EmitterSpec
import io.legado.app.core.inkburst.emit.LcgSequence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * emit 子包单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 * 覆盖：同种子同批次可复现、锥角 / 速率 / 活力区间、上限截断留痕、负请求收敛、
 * 出生点保留、LCG 确定性与非卡死、零锥角同向、规格非法入参抛错。
 */
class EmitTest {

    private fun spec(maxCount: Int = 20, seed: Int = 7) =
        EmitterSpec(baseAngle = 0.0, spread = 0.8, baseSpeed = 120.0, maxCount = maxCount, seed = seed)

    @Test
    fun `same spec and batch reproduces identical batch`() {
        val a = Emitter(spec()).emit(ox = 30.0, oy = 40.0, requested = 8, batchSeq = 0, dtMs = 16L)
        val b = Emitter(spec()).emit(ox = 30.0, oy = 40.0, requested = 8, batchSeq = 0, dtMs = 16L)
        assertEquals(a.emitted, b.emitted)
        assertEquals(a.particles.size, b.particles.size)
        assertEquals(a.particles[0].vx, b.particles[0].vx, 1e-12)
        assertEquals(a.particles[0].vy, b.particles[0].vy, 1e-12)
        assertEquals(a.particles[0].angle, b.particles[0].angle, 1e-12)
        assertEquals(a.particles[0].speed, b.particles[0].speed, 1e-12)
    }

    @Test
    fun `different batch seq yields different stream`() {
        val a = Emitter(spec(seed = 11)).emit(0.0, 0.0, requested = 6, batchSeq = 0, dtMs = 16L)
        val b = Emitter(spec(seed = 11)).emit(0.0, 0.0, requested = 6, batchSeq = 1, dtMs = 16L)
        val la = a.particles.map { it.speed }
        val lb = b.particles.map { it.speed }
        assertTrue(la != lb)
    }

    @Test
    fun `cone angle stays within half spread`() {
        val s = EmitterSpec(baseAngle = 0.3, spread = 0.8, baseSpeed = 100.0, maxCount = 30, seed = 5)
        val r = Emitter(s).emit(0.0, 0.0, requested = 30, batchSeq = 2, dtMs = 16L)
        for (p: EmitParticle in r.particles) {
            assertTrue(p.angle >= 0.3 - 0.8 - 1e-12 && p.angle <= 0.3 + 0.8 + 1e-12)
        }
        assertEquals(30, r.emitted)
    }

    @Test
    fun `speed and energy stay in declared bands`() {
        val r = Emitter(spec()).emit(0.0, 0.0, requested = 20, batchSeq = 0, dtMs = 16L)
        for (p in r.particles) {
            assertTrue(p.speed >= 0.0 && p.speed <= 120.0 + 1e-12)
            assertTrue(p.energy >= 0.5 - 1e-12 && p.energy <= 1.0 + 1e-12)
        }
    }

    @Test
    fun `over cap truncation leaves trace counts`() {
        val r = Emitter(spec(maxCount = 20)).emit(0.0, 0.0, requested = 100, batchSeq = 0, dtMs = 16L)
        assertEquals(100, r.requested)
        assertEquals(20, r.emitted)
        assertEquals(80, r.dropped)
        assertTrue(r.capped)
    }

    @Test
    fun `under limit emits all without cap`() {
        val r = Emitter(spec(maxCount = 20)).emit(0.0, 0.0, requested = 12, batchSeq = 0, dtMs = 16L)
        assertEquals(12, r.emitted)
        assertEquals(0, r.dropped)
        assertFalse(r.capped)
    }

    @Test
    fun `negative request clamps to empty batch`() {
        val r = Emitter(spec()).emit(0.0, 0.0, requested = -7, batchSeq = 0, dtMs = 16L)
        assertEquals(0, r.requested)
        assertEquals(0, r.emitted)
        assertEquals(0, r.dropped)
        assertTrue(r.particles.isEmpty())
    }

    @Test
    fun `origin coordinates preserved on every particle`() {
        val r = Emitter(spec()).emit(ox = 33.5, oy = -12.0, requested = 10, batchSeq = 4, dtMs = 16L)
        for (p in r.particles) {
            assertEquals(33.5, p.x, 1e-12)
            assertEquals(-12.0, p.y, 1e-12)
        }
    }

    @Test
    fun `lcg same seed replays same unit stream`() {
        val a = LcgSequence(42)
        val b = LcgSequence(42)
        repeat(4) {
            assertEquals(a.nextUnit(), b.nextUnit(), 1e-12)
        }
    }

    @Test
    fun `lcg zero seed does not lock at zero`() {
        val rng = LcgSequence(0)
        assertTrue(rng.nextUnit() > 0.0)
    }

    @Test
    fun `zero spread keeps every particle same angle`() {
        val s = EmitterSpec(baseAngle = 1.2, spread = 0.0, baseSpeed = 80.0, maxCount = 15, seed = 3)
        val r = Emitter(s).emit(0.0, 0.0, requested = 15, batchSeq = 0, dtMs = 16L)
        val first = r.particles.first().angle
        for (p in r.particles) assertEquals(first, p.angle, 1e-12)
    }

    @Test
    fun `spec rejects illegal spread`() {
        assertThrows(IllegalArgumentException::class.java) {
            EmitterSpec(baseAngle = 0.0, spread = 3.5, baseSpeed = 80.0, maxCount = 5, seed = 1)
        }
    }

    @Test
    fun `spec rejects negative base speed`() {
        assertThrows(IllegalArgumentException::class.java) {
            EmitterSpec(baseAngle = 0.0, spread = 0.5, baseSpeed = -1.0, maxCount = 5, seed = 1)
        }
    }
}
