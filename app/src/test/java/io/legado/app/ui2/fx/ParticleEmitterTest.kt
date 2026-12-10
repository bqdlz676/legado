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
        first.step(0.016f)
        second.step(0.016f)
        val fa = first.snapshot()
        val sb = second.snapshot()
        // 爆发点由调用方给定，两团都出生在 (100f,100f)（ParticleEmitter.kt:44-46），x/y 必然逐个相同；
        // seed 经 hash01 派生的是 vx/vy/life/size（ParticleEmitter.kt:40-43），比速度分量才度量得到「不同 seed 不同形态」。
        assertTrue(fa.zip(sb).any { (a, b) -> a.vx != b.vx || a.vy != b.vy })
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
        // 为什么不比「位置和变大」：初速最大 220px/s（ParticleEmitter.kt:41）、重力终端仅约 0.64px/s，
        // 净位移朝上还是朝下由 seed 派生的初速符号决定，黑盒位置断言会随种子抛硬币；
        // 原来的 120 步 × 0.016s = 1.92s 也已越过 life 上限 1.2s（寿命 0.5–1.2s，ParticleEmitter.kt:42），粒子全被回收、快照为空。
        // 因此改到最短寿命窗口内（20×0.016=0.32s < 0.5s，不触发回收）核对积分递推本身；
        // y 向下为正（Particle.kt:7），递推式见 ParticleEmitter.kt:76-80，常量 :100-101：
        // vy_n = (vy_{n-1} + 0.6f·dt) · 0.985^(dt·60)，y_n = y_{n-1} + vy_{n-1}·dt。
        val dt = 0.016f
        val gravity = 0.6f
        val damp = Math.pow(0.985, (dt * 60f).toDouble()).toFloat()
        val e = emitter().apply { burst(100f, 100f, 16, seed = 13) }
        var prev = e.snapshot()
        assertEquals(16, prev.size)
        repeat(20) { step ->
            e.step(dt)
            val next = e.snapshot()
            assertEquals("窗口内不应有粒子被回收（第 ${step + 1} 步）", prev.size, next.size)
            prev.zip(next).forEach { (p, q) ->
                assertEquals("vy 必须按重力递推", (p.vy + gravity * dt) * damp, q.vy, 1e-4f)
                assertEquals("位移必须用步进前的速度", p.y + p.vy * dt, q.y, 1e-4f)
            }
            prev = next
        }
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
