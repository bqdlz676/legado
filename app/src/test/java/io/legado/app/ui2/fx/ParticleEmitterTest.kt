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
    fun `same seed burst is field-for-field reproducible`() {
        val first = emitter().apply { burst(100f, 100f, 10, seed = 42) }
        val second = emitter().apply { burst(100f, 100f, 10, seed = 42) }
        val fa = first.snapshot()
        val sb = second.snapshot()
        assertEquals(fa.size, sb.size)
        fa.zip(sb).forEach { (a, b) ->
            assertEquals(a.x, b.x, 0f)
            assertEquals(a.y, b.y, 0f)
            assertEquals(a.vx, b.vx, 0f)
            assertEquals(a.vy, b.vy, 0f)
            assertEquals(a.life, b.life, 0f)
            assertEquals(a.maxLife, b.maxLife, 0f)
            assertEquals(a.size, b.size, 0f)
            assertEquals(a.seed, b.seed)
        }
    }

    @Test
    fun `different seed produces different particle layout`() {
        val first = emitter().apply { burst(100f, 100f, 10, seed = 1) }
        val second = emitter().apply { burst(100f, 100f, 10, seed = 2) }
        first.step(0.016f)
        second.step(0.016f)
        val fa = first.snapshot()
        val sb = second.snapshot()
        assertEquals(10, fa.size)
        assertEquals(10, sb.size)
        val (a, b) = fa.zip(sb).first()
        // 首粒在一步积分后，x 或 y 至少相差 0.5px（两 seed 布局必须可分辨）
        assertTrue(
            kotlin.math.abs(a.x - b.x) >= 0.5f ||
                kotlin.math.abs(a.y - b.y) >= 0.5f
        )
        // 且整团槽位布局不重合
        assertTrue(fa.zip(sb).any { (x, y) -> x.x != y.x || x.y != y.y })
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
        val e = emitter().apply { burst(100f, 100f, 16, seed = 7) }
        val before = e.snapshot().sumOf { it.y.toDouble() }
        repeat(10) { e.step(0.016f) }
        val mid = e.snapshot().sumOf { it.y.toDouble() }
        repeat(10) { e.step(0.016f) }
        val after = e.snapshot().sumOf { it.y.toDouble() }
        // 10 步后整体已下移；10→20 步继续下移（单调）；20 步累计下移不少于 50px
        assertTrue(mid > before)
        assertTrue(after > mid)
        assertTrue(after - before >= 50.0)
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
}
