package io.legado.app.core.a2.burst2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * burst2 三包件（Seed / Life / BurstStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：极坐标撒点、半径幂律衰减；粒子数 ≤0 或半径 ≤0 判
 * invalid；抖动超 ±半格钳制标 clamped；寿命耗尽剔除；初速 ≤0 判 invalid 归 0。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Burst2Test {

    /** 正常：撒点数量等于请求数，半径不超峰值，首粒落在最外圈。 */
    @Test
    fun scatterProducesRequestedCount() {
        val result = Seed.scatter(count = 8, peakRadius = 5.0, jitter = 0.1)
        assertFalse(result.invalid)
        assertFalse(result.clamped)
        assertEquals(8, result.particles.size)
        assertEquals(5.0, result.particles.first().radius, 1e-9)
        assertTrue(result.particles.all { it.radius <= 5.0 })
    }

    /** 正常：半径按幂律向内收拢，序号越靠内半径越小。 */
    @Test
    fun radiusDecaysPowerLaw() {
        val result = Seed.scatter(count = 6, peakRadius = 4.0, jitter = 0.0)
        val radii = result.particles.map { it.radius }
        for (i in 1 until radii.size) {
            assertTrue(radii[i - 1] >= radii[i])
        }
    }

    /** 边界：单粒子撒点不报错，半径等于峰值。 */
    @Test
    fun singleParticleScatter() {
        val result = Seed.scatter(count = 1, peakRadius = 2.0, jitter = 0.0)
        assertEquals(1, result.particles.size)
        assertEquals(2.0, result.particles.first().radius, 1e-9)
    }

    /** 非法：粒子数为 0 判 invalid，不落粒子。 */
    @Test
    fun zeroParticleCountInvalid() {
        val result = Seed.scatter(count = 0, peakRadius = 3.0, jitter = 0.0)
        assertTrue(result.invalid)
        assertTrue(result.particles.isEmpty())
    }

    /** 非法：负粒子数同样判 invalid。 */
    @Test
    fun negativeParticleCountInvalid() {
        val result = Seed.scatter(count = -5, peakRadius = 3.0, jitter = 0.0)
        assertTrue(result.invalid)
        assertTrue(result.particles.isEmpty())
    }

    /** 非法：峰值半径 ≤0 判 invalid。 */
    @Test
    fun nonPositivePeakRadiusInvalid() {
        val zero = Seed.scatter(count = 4, peakRadius = 0.0, jitter = 0.0)
        val negative = Seed.scatter(count = 4, peakRadius = -1.0, jitter = 0.0)
        assertTrue(zero.invalid)
        assertTrue(negative.invalid)
    }

    /** 边界：抖动量在 ±半格内不标 clamped。 */
    @Test
    fun jitterWithinHalfSlotNotClamped() {
        val halfSlot = Math.PI / 4
        val result = Seed.scatter(count = 4, peakRadius = 2.0, jitter = halfSlot * 0.5)
        assertFalse(result.clamped)
        assertEquals(4, result.particles.size)
    }

    /** 边界：抖动量超半格钳制到边界并标 clamped，角度不越出合法区间。 */
    @Test
    fun jitterBeyondHalfSlotClamped() {
        val halfSlot = Math.PI / 4
        val result = Seed.scatter(count = 4, peakRadius = 2.0, jitter = halfSlot * 2)
        assertTrue(result.clamped)
        assertTrue(result.particles.all { it.angle >= -halfSlot && it.angle < 2 * Math.PI + halfSlot })
    }

    /** 正常：寿命内推进，剩余帧线性扣减，粒子留在活跃集。 */
    @Test
    fun aliveParticleLosesFrames() {
        val particle = LifeParticle(id = 1, x0 = 0.0, y0 = 0.0, lifeFrames = 10)
        val result = Life.advance(listOf(particle), velocity = 10.0, gravity = 0.0, elapsedFrames = 4)
        assertTrue(result.active.isNotEmpty())
        assertFalse(result.invalid)
        assertEquals(0, result.deadCount)
        assertEquals(6, result.active.first().remainingFrames)
    }

    /** 正常：寿命耗尽的粒子被剔除，计入 deadCount。 */
    @Test
    fun exhaustedParticleRemovedAsDead() {
        val particle = LifeParticle(id = 2, x0 = 0.0, y0 = 0.0, lifeFrames = 2)
        val result = Life.advance(listOf(particle), velocity = 10.0, gravity = 0.0, elapsedFrames = 4)
        assertTrue(result.active.isEmpty())
        assertEquals(1, result.deadCount)
    }

    /** 非法：初速 ≤0 标 invalid，速度归 0，粒子不发生水平漂移。 */
    @Test
    fun nonPositiveVelocityInvalidZeroed() {
        val particle = LifeParticle(id = 3, x0 = 1.0, y0 = 2.0, lifeFrames = 5)
        val result = Life.advance(listOf(particle), velocity = -3.0, gravity = 0.0, elapsedFrames = 2)
        assertTrue(result.invalid)
        assertEquals(1.0, result.active.first().x, 1e-9)
    }

    /** 正常：重力抛体位移按水平匀速 + 纵向二次项结算。 */
    @Test
    fun gravityProjectileDisplacement() {
        val particle = LifeParticle(id = 4, x0 = 0.0, y0 = 0.0, lifeFrames = 10)
        val result = Life.advance(listOf(particle), velocity = 10.0, gravity = 20.0, elapsedFrames = 2)
        val step = result.active.first()
        assertEquals(20.0, step.x, 1e-9)
        assertEquals(20.0, step.y, 1e-9)
    }

    /** 统计：发射次数、粒子峰值、剔除/钳制/非法计数与平均存活帧逐项对账。 */
    @Test
    fun burstRecorderAggregatesMarkers() {
        val recorder = BurstStatsRecorder()
        recorder.record(Seed.scatter(count = 8, peakRadius = 5.0, jitter = 0.1))
        recorder.record(Seed.scatter(count = 0, peakRadius = 1.0, jitter = 0.0))
        val alive = LifeParticle(id = 1, x0 = 0.0, y0 = 0.0, lifeFrames = 10)
        val dead = LifeParticle(id = 2, x0 = 0.0, y0 = 0.0, lifeFrames = 1)
        recorder.record(Life.advance(listOf(alive, dead), velocity = 5.0, gravity = 0.0, elapsedFrames = 3))

        val stats = recorder.snapshot()
        assertEquals(2, stats.burstCount)
        assertEquals(8, stats.peakParticles)
        assertEquals(1, stats.dead)
        assertEquals(1, stats.invalid)
        assertEquals(7.0, stats.averageAliveFrames, 1e-9)
    }

    /** 统计：无任何记录时空基线逐项归零，平均存活帧不除零。 */
    @Test
    fun emptyBurstStatsAllZero() {
        val stats = BurstStatsRecorder().snapshot()
        assertEquals(BurstStats.Empty, stats)
        assertEquals(0.0, stats.averageAliveFrames, 0.0)
    }
}
