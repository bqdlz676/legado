package io.legado.app.core.text.layout.inkburst

import io.legado.app.core.random.DeterministicRng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨爆粒子内核单测：非法寿命、进度归一、同种子复现、空批次与负散布钳制、
 * 位移增量、阻尼递减、静止阈值归零、出界回收、超容量按 age 淘汰、统计复算。
 * 纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class InkBurstKernelTest {

    private fun particle(
        id: Long = 1L,
        x: Double = 50.0,
        y: Double = 50.0,
        vx: Double = 2.0,
        vy: Double = 0.0,
        lifeMs: Long = 1000L,
        ageMs: Long = 0L,
        seed: Long = 0L,
    ) = InkParticle(id, x, y, vx, vy, lifeMs, ageMs, seed)

    // ① lifeMs ≤0 判 invalid：0 与负值都非法；正寿命不非法。
    @Test
    fun `lifeMs non positive judged invalid`() {
        assertTrue(particle(lifeMs = 0L).invalid)
        assertTrue(particle(lifeMs = -5L).invalid)
        assertFalse(particle(lifeMs = 100L).invalid)
    }

    // ② progress 归一正确并钳到 0..1：中点 0.5，到寿 1，超寿钳 1，负龄钳 0，非法按 0。
    @Test
    fun `progress normalized and clamped to unit range`() {
        assertEquals(0.0, particle(lifeMs = 1000L, ageMs = 0L).progress, 1e-9)
        assertEquals(0.5, particle(lifeMs = 1000L, ageMs = 500L).progress, 1e-9)
        assertEquals(1.0, particle(lifeMs = 1000L, ageMs = 1000L).progress, 1e-9)
        assertEquals(1.0, particle(lifeMs = 1000L, ageMs = 1500L).progress, 1e-9)
        assertEquals(0.0, particle(lifeMs = 1000L, ageMs = -10L).progress, 1e-9)
        assertEquals(0.0, particle(lifeMs = 0L, ageMs = 0L).progress, 1e-9)
    }

    // ③ 同种子两次播种：逐字段相等（data class 全等比较），供截图 / 回放钉帧。
    @Test
    fun `same seed seedings equal field by field`() {
        val first = BurstSeed.seed(8, 10.0, 20.0, 30.0, DeterministicRng(42L)).particles
        val second = BurstSeed.seed(8, 10.0, 20.0, 30.0, DeterministicRng(42L)).particles
        assertEquals(first.size, second.size)
        first.forEachIndexed { index, p ->
            assertEquals(p, second[index])
        }
    }

    // ④ count ≤0 返回空：0 与负数都不抛、不出粒子。
    @Test
    fun `non positive count returns empty`() {
        assertTrue(BurstSeed.seed(0, 0.0, 0.0, 10.0, DeterministicRng(1L)).particles.isEmpty())
        assertTrue(BurstSeed.seed(-3, 0.0, 0.0, 10.0, DeterministicRng(1L)).particles.isEmpty())
    }

    // ⑤ spreadPx<0 钳制标 clamped；非负不标；钳到 0 后初速为 0。
    @Test
    fun `negative spread clamped and flagged`() {
        val negative = BurstSeed.seed(4, 0.0, 0.0, -4.0, DeterministicRng(7L))
        assertTrue(negative.clamped)
        negative.particles.forEach {
            assertEquals(0.0, it.speed, 1e-9)
        }

        val normal = BurstSeed.seed(4, 0.0, 0.0, 10.0, DeterministicRng(7L))
        assertFalse(normal.clamped)
    }

    // ⑥ step 后位置按速度增量：无阻尼无重力时位移 = 速度 × dtMs。
    @Test
    fun `position advances by velocity times delta`() {
        val start = particle(vx = 2.0, vy = 3.0)
        val result = Decay.step(listOf(start), dtMs = 10.0, dragPerSec = 0.0, gravity = 0.0)
        val moved = result.particles.first()
        assertEquals(70.0, moved.x, 1e-9)
        assertEquals(80.0, moved.y, 1e-9)
        assertEquals(start.vx, moved.vx, 1e-9)
        assertEquals(start.vy, moved.vy, 1e-9)
    }

    // ⑦ 阻尼积分使速度递减：指数保留率 <1，同帧后速率低于初速；阻尼为 0 不泄速。
    @Test
    fun `damping integration reduces speed`() {
        val start = particle(vx = 10.0, vy = 0.0)
        val damped = Decay.step(listOf(start), dtMs = 100.0, dragPerSec = 1.0, gravity = 0.0)
        assertTrue(damped.particles.first().speed < start.speed)

        val free = Decay.step(listOf(start), dtMs = 100.0, dragPerSec = 0.0, gravity = 0.0)
        assertEquals(start.speed, free.particles.first().speed, 1e-9)
    }

    // ⑧ 低于静止阈值速度归零：残速被直接清掉，不留下无限微抖。
    @Test
    fun `speed below rest threshold zeroed`() {
        val slow = particle(vx = 2.0e-4, vy = 2.0e-4)
        val result = Decay.step(listOf(slow), dtMs = 16.0, dragPerSec = 0.0, gravity = 0.0)
        val settled = result.particles.first()
        assertEquals(0.0, settled.vx, 1e-12)
        assertEquals(0.0, settled.vy, 1e-12)
    }

    // ⑨ 出界粒子被回收；到寿、非法一并回收；框内活粒子留存。
    @Test
    fun `out of bounds and dead particles recycled`() {
        val bounds = Recycle.Bounds(0.0, 0.0, 100.0, 100.0)
        val inside = particle(id = 1L, x = 50.0, y = 50.0)
        val outside = particle(id = 2L, x = 150.0, y = 50.0)
        val dead = particle(id = 3L, x = 50.0, y = 50.0, lifeMs = 100L, ageMs = 100L)
        val invalid = particle(id = 4L, x = 50.0, y = 50.0, lifeMs = 0L)

        val result = Recycle.recycle(listOf(inside, outside, dead, invalid), bounds, maxAlive = 512)
        assertEquals(1, result.alive.size)
        assertEquals(inside.id, result.alive.first().id)
        assertEquals(3, result.recycledCount)
        assertEquals(0, result.culledCount)
    }

    // ⑩ 超 maxAlive 按 age 降序淘汰标 culled：最老先让位，留存最年轻的一批。
    @Test
    fun `over capacity culled by age descending`() {
        val bounds = Recycle.Bounds(0.0, 0.0, 100.0, 100.0)
        val old = particle(id = 1L, ageMs = 100L)
        val middle = particle(id = 2L, ageMs = 50L)
        val young = particle(id = 3L, ageMs = 10L)

        val result = Recycle.recycle(listOf(old, middle, young), bounds, maxAlive = 2)
        assertEquals(2, result.alive.size)
        assertEquals(1, result.culledCount)
        assertEquals(setOf(50L, 10L), result.alive.map { it.ageMs }.toSet())
        assertFalse(result.clamped)

        // maxAlive ≤0 回落默认 512 并标 clamped，不抛。
        val fallback = Recycle.recycle(listOf(old, middle, young), bounds, maxAlive = 0)
        assertTrue(fallback.clamped)
        assertEquals(3, fallback.alive.size)
    }

    // ⑪ 统计与输入一致：存活数、回收 / 非法 / 钳制 / 淘汰次数、平均 age 与平均速度独立复算；空列表全零不除零。
    @Test
    fun `burst stats match independent input recomputation`() {
        val alive = listOf(
            particle(id = 1L, ageMs = 10L, vx = 3.0, vy = 4.0), // speed 5
            particle(id = 2L, ageMs = 30L, vx = 0.0, vy = 2.0), // speed 2
        )
        val stats = BurstStats.of(
            alive = alive,
            recycledCount = 4,
            invalidCount = 1,
            clampedCount = 2,
            culledCount = 3,
        )

        assertEquals(2, stats.aliveCount)
        assertEquals(4, stats.recycledCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(3, stats.culledCount)
        assertEquals(20.0, stats.averageAgeMs, 1e-9)
        assertEquals(3.5, stats.averageSpeed, 1e-9)

        val empty = BurstStats.of(emptyList(), 0, 0, 0, 0)
        assertEquals(BurstStats.Empty, empty)
        assertEquals(0, empty.aliveCount)
        assertEquals(0.0, empty.averageAgeMs, 1e-9)
        assertEquals(0.0, empty.averageSpeed, 1e-9)
    }
}
