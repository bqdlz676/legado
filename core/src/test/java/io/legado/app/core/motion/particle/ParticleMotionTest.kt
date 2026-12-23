package io.legado.app.core.motion.particle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 粒子预算 / 生成 / 生命周期 / 淘汰单测（纯 JVM，只用 org.junit + JDK，不引 Android 类型）。
 *
 * 覆盖口径：预算两档与夹取；坏帧不砍；确定性生成同种子同结果；索引 / 种子分化；速率边界；
 * 寿命推进与进度归一；淡出端点；高权重留存；并列按 id 稳定决出；淘汰顺序可复现；空保留。
 */
class ParticleMotionTest {

    @Test
    fun `fast frame tier grants full capacity`() {
        // 10ms ≤ 16.6ms：给满槽。
        assertEquals(100, ParticleBudget.available(frameMs = 10.0, capacity = 100, lowEnd = 20))
    }

    @Test
    fun `slow frame tier drops to low end`() {
        // 40ms > 33ms：压到下限。
        assertEquals(20, ParticleBudget.available(frameMs = 40.0, capacity = 100, lowEnd = 20))
    }

    @Test
    fun `middle band settles between lower and upper`() {
        // 25ms 介于两档：上下限中值 60。
        val count = ParticleBudget.available(frameMs = 25.0, capacity = 100, lowEnd = 20)
        assertEquals(60, count)
        assertTrue(count in 20..100)
    }

    @Test
    fun `budget clamps low end to capacity`() {
        // 下限高于上限：下限收敛到上限，不出现负槽位。
        assertEquals(50, ParticleBudget.available(frameMs = 10.0, capacity = 50, lowEnd = 80))
    }

    @Test
    fun `bad frame duration keeps full capacity`() {
        // NaN / 负帧时坏帧不砍粒子。
        assertEquals(100, ParticleBudget.available(frameMs = Double.NaN, capacity = 100, lowEnd = 20))
        assertEquals(100, ParticleBudget.available(frameMs = -1.0, capacity = 100, lowEnd = 20))
    }

    @Test
    fun `spawn is deterministic for same index and seed`() {
        val a = ParticleSpawn.spawn(index = 3, seed = 7, speed = 100.0, baseAngle = 0.0, spread = 1.0)
        val b = ParticleSpawn.spawn(index = 3, seed = 7, speed = 100.0, baseAngle = 0.0, spread = 1.0)
        assertEquals(a.vx, b.vx, 1e-12)
        assertEquals(a.vy, b.vy, 1e-12)
        assertEquals(a.angle, b.angle, 1e-12)
    }

    @Test
    fun `spawn differs across index and seed`() {
        assertTrue(ParticleSpawn.hash(0, 7) != ParticleSpawn.hash(1, 7))
        assertTrue(ParticleSpawn.hash(0, 7) != ParticleSpawn.hash(0, 8))
    }

    @Test
    fun `spawn speed stays within non negative half range`() {
        val spawn = ParticleSpawn.spawn(index = 5, seed = 3, speed = 100.0, baseAngle = Math.PI / 2, spread = 0.5)
        assertTrue(spawn.speed >= 0.0)
        assertTrue(spawn.speed <= 100.0)
        assertTrue(spawn.speed >= 50.0 - 1e-9)
    }

    @Test
    fun `life advance decrements remaining life`() {
        assertEquals(0.9, ParticleLife.advance(life = 1.0, dt = 0.1), 1e-9)
        assertEquals(0.0, ParticleLife.advance(life = 0.05, dt = 0.1), 1e-9)
    }

    @Test
    fun `life progress normalizes into unit range`() {
        assertEquals(0.5, ParticleLife.progress(life = 0.5, maxLife = 1.0), 1e-9)
        assertEquals(1.0, ParticleLife.progress(life = 0.0, maxLife = 1.0), 1e-9)
        assertEquals(1.0, ParticleLife.progress(life = 0.5, maxLife = 0.0), 1e-9)
    }

    @Test
    fun `alpha fades from solid to transparent`() {
        assertEquals(1.0, ParticleLife.alpha(0.0), 1e-9)
        assertEquals(0.0, ParticleLife.alpha(1.0), 1e-9)
        assertTrue(ParticleLife.alpha(0.5) in 0.0..1.0)
    }

    @Test
    fun `cull keeps highest weight`() {
        val items = listOf(Weighted(0, 0.2), Weighted(1, 0.9), Weighted(2, 0.5))
        val kept = ParticleCull.keep(items, keep = 1)
        assertEquals(1, kept.size)
        assertEquals(1, kept[0].id)
    }

    @Test
    fun `cull tie breaks by smaller id stably`() {
        val items = listOf(Weighted(1, 0.8), Weighted(0, 0.8))
        val kept = ParticleCull.keep(items, keep = 1)
        assertEquals(0, kept[0].id)
    }

    @Test
    fun `cull eliminated order is reproducible`() {
        val items = listOf(Weighted(0, 0.2), Weighted(1, 0.9), Weighted(2, 0.5))
        val first = ParticleCull.eliminatedIds(items, keep = 1)
        val second = ParticleCull.eliminatedIds(items, keep = 1)
        assertEquals(listOf(2, 0), first)
        assertEquals(first, second)
    }

    @Test
    fun `cull with non positive keep yields empty`() {
        val items = listOf(Weighted(0, 0.9), Weighted(1, 0.4))
        assertTrue(ParticleCull.keep(items, keep = 0).isEmpty())
        assertTrue(ParticleCull.eliminatedIds(items, keep = 0).size == 2)
    }
}
