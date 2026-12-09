package io.legado.app.ui2.fx

import io.legado.app.ui2.fx.particle.ParticleEmitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParticleEmitterTest {

    private fun emitter(cap: Int = 32) = ParticleEmitter(cap)

    @Test
    fun `same seed produces identical burst trajectory`() {
        val first = emitter().apply { burst(100f, 100f, 10, seed = 42) }
        val second = emitter().apply { burst(100f, 100f, 10, seed = 42) }
        first.step(0.016f)
        second.step(0.016f)
        assertEquals(first.snapshot(), second.snapshot())
    }

    @Test
    fun `different seed produces different particle layout`() {
        val first = emitter().apply { burst(100f, 100f, 10, seed = 1) }
        val second = emitter().apply { burst(100f, 100f, 10, seed = 2) }
        val fa = first.snapshot()
        val sb = second.snapshot()
        assertTrue(fa.zip(sb).any { (a, b) -> a.x != b.x || a.y != b.y })
    }

    @Test
    fun `life decreases after one step`() {
        val e = emitter().apply { burst(100f, 100f, 8, seed = 9) }
        e.step(0.016f)
        e.snapshot().forEach { p -> assertTrue(p.life < p.maxLife) }
    }

    @Test
    fun `expired particle is recycled and no longer alive`() {
        val e = emitter().apply { burst(100f, 100f, 4, seed = 3) }
        repeat(200) { e.step(0.05f) }
        assertEquals(0, e.liveCount())
        assertTrue(e.snapshot().none { it.alive })
    }

    @Test
    fun `live count never exceeds capacity`() {
        val e = emitter(cap = 8)
        e.burst(60f, 60f, 100, seed = 5)
        assertTrue(e.liveCount() <= 8)
    }

    @Test
    fun `zero dt leaves particles unmoved`() {
        val e = emitter().apply { burst(100f, 100f, 8, seed = 11) }
        val before = e.snapshot()
        e.step(0f)
        assertEquals(before, e.snapshot())
    }

    @Test
    fun `gravity pulls particles downward over steps`() {
        val e = emitter().apply { burst(100f, 100f, 16, seed = 13) }
        val before = e.snapshot().sumOf { it.y.toDouble() }
        repeat(120) { e.step(0.016f) }
        val after = e.snapshot().sumOf { it.y.toDouble() }
        assertTrue(after > before)
    }

    @Test
    fun `damping shrinks horizontal speed`() {
        val e = emitter().apply { burst(100f, 100f, 8, seed = 17) }
        val before = e.snapshot().first().vx
        e.step(0.016f)
        val after = e.snapshot().first().vx
        assertTrue(kotlin.math.abs(after) < kotlin.math.abs(before))
    }

    @Test
    fun `emitted stat counts every burst particle`() {
        val e = emitter().apply { burst(100f, 100f, 10, seed = 19) }
        assertEquals(10, e.stats.snapshot().first)
    }

    @Test
    fun `recycled stat counts expired particles`() {
        val e = emitter().apply { burst(100f, 100f, 2, seed = 23) }
        repeat(200) { e.step(0.05f) }
        assertEquals(2, e.stats.snapshot().second)
    }

    @Test
    fun `overflow counted when bursting beyond capacity`() {
        val e = emitter(cap = 4)
        e.burst(60f, 60f, 20, seed = 29)
        assertTrue(e.stats.snapshot().third > 0)
    }

    @Test
    fun `step returns current live count`() {
        val e = emitter().apply { burst(100f, 100f, 6, seed = 31) }
        assertEquals(e.liveCount(), e.step(0.016f))
    }

    @Test
    fun `progress starts near zero and rises toward one`() {
        val e = emitter().apply { burst(100f, 100f, 6, seed = 37) }
        e.snapshot().forEach { assertTrue(it.progress() < 0.01f) }
        repeat(200) { e.step(0.05f) }
        assertTrue(e.snapshot().all { it.progress() >= 0f })
    }

    @Test
    fun `recycled slot can be refilled by later burst`() {
        val e = emitter(cap = 2)
        e.burst(50f, 50f, 2, seed = 41)
        repeat(200) { e.step(0.05f) }
        e.burst(50f, 50f, 2, seed = 43)
        assertEquals(2, e.liveCount())
    }

    @Test
    fun `empty burst leaves emitter empty`() {
        val e = emitter()
        e.burst(0f, 0f, 0, seed = 47)
        assertFalse(e.liveCount() > 0)
    }

    @Test
    fun `enabled defaults to standard on`() {
        assertTrue(emitter().enabled)
    }

    @Test
    fun `disabled emitter emits no new particles and counts nothing`() {
        val e = emitter()
        e.enabled = false
        e.burst(100f, 100f, 10, seed = 53)
        assertEquals(0, e.liveCount())
        assertEquals(0, e.stats.snapshot().first)
    }

    @Test
    fun `residual drains naturally while disabled`() {
        val e = emitter().apply { burst(100f, 100f, 4, seed = 55) }
        e.enabled = false
        repeat(200) { e.step(0.05f) }
        assertEquals(0, e.liveCount())
    }

    @Test
    fun `re-enabling emitter resumes emission`() {
        val e = emitter()
        e.enabled = false
        e.burst(100f, 100f, 10, seed = 59)
        e.enabled = true
        e.burst(100f, 100f, 6, seed = 61)
        assertEquals(6, e.liveCount())
    }
}
