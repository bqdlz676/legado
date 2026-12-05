package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨爆粒子轨迹内核单测：主路径（粒数分配 / 主簇前向 / 散簇全向 / 重力下坠 / 阻尼减速 /
 * 半径收缩 / 浓度稀释 / 落地留渍 / 确定性复现 / 硬截断）+ 边界（粒数 0 / dt 与非有限 /
 * 阻尼越界 / 初速为负 / 上限小于最小簇数 / 零方向 / 异种子发散）。只写不跑留 B 段 CI。
 */
class InkBurstParticlesTest {

    /** 推演门面：主方向朝 +x、固定种子、默认配置；调参用 copy 配置覆盖。 */
    private fun burst(
        count: Int,
        dt: Double = DEFAULT_DT,
        seed: Long = 7L,
        config: InkBurstParticlesConfig = InkBurstParticlesConfig.Default,
        dirX: Double = 1.0,
        dirY: Double = 0.0,
    ): InkBurstOutcome = InkBurstParticles.burst(
        input = BurstTrajectoryInput(0.0, 0.0, dirX, dirY, count, dt),
        seed = seed,
        config = config,
    )

    /** 取正常成爆粒子列表；非 Burst 态类型转换即抛错，测试失败，不做假兜底。 */
    private fun burstParticles(outcome: InkBurstOutcome): List<BurstParticle> =
        (outcome as InkBurstOutcome.Burst).particles

    /** 连续推进 n 帧；每帧都须仍是 Burst 态，否则类型转换抛错让测试失败。 */
    private fun advanceFrames(
        snapshot: BurstFrameSnapshot,
        config: InkBurstParticlesConfig,
        n: Int,
    ): BurstFrameSnapshot {
        var s = snapshot
        repeat(n) {
            s = BurstFrameSnapshot(
                s.frame + 1,
                burstParticles(InkBurstParticles.advance(s, DEFAULT_DT, config)),
            )
        }
        return s
    }

    @Test
    fun `emitted particle count matches request and every value is finite`() {
        val particles = burstParticles(burst(count = 24))
        assertEquals(24, particles.size)
        particles.forEach { p ->
            assertTrue("坐标须有限", p.x.isFinite() && p.y.isFinite())
            assertTrue("速度须有限", p.vx.isFinite() && p.vy.isFinite())
            assertTrue("半径须非负有限", p.radius >= 0.0 && p.radius.isFinite())
            assertTrue("浓度落在 [0,1]", p.concentration in 0.0..1.0)
            assertTrue("生命比例落在 [0,1]", p.lifeRatio in 0.0..1.0)
        }
    }

    @Test
    fun `main cluster projects forward along the stroke direction`() {
        val main = burstParticles(burst(count = 30)).filter { it.cluster == BurstCluster.MAIN }
        assertTrue("主簇至少应有一粒", main.isNotEmpty())
        // 半张角 0.6 弧度 < π/2，前向分量（朝 +x）恒为正。
        main.forEach { assertTrue("主簇前向分量须为正", it.vx > 0.0) }
    }

    @Test
    fun `scatter cluster sprays across the full circle`() {
        val scatter = burstParticles(burst(count = 50)).filter { it.cluster == BurstCluster.SCATTER }
        assertTrue("散簇至少应有一粒", scatter.isNotEmpty())
        assertTrue("散簇须含朝后飞溅的粒子", scatter.any { it.vx < 0.0 })
        assertTrue("散簇须含朝前飞溅的粒子", scatter.any { it.vx > 0.0 })
    }

    @Test
    fun `gravity pulls the burst downward on average`() {
        val config = InkBurstParticlesConfig(gravityY = 30.0)
        val initial = burstParticles(burst(count = 24, config = config))
        val snapshot = BurstFrameSnapshot(0, initial)
        // 有限样本初速竖向偏置非零，单帧重力冲量不足以翻正；逐帧累计重力后平均 vy 须向下为正。
        // 取 20 帧累计：初始竖向样本偏置随阻尼衰减、重力冲量逐帧线性累积，20 帧处重力项已稳定压倒
        // 初速偏置，避开 8 帧内偏置与重力冲量相抵、均值仍为负的临界窗。
        val advanced = advanceFrames(snapshot, config, 20).particles
        val meanVy = advanced.map { it.vy }.average()
        // 初始 vy 关于 0 对称，重力逐帧叠向下分量；累计数帧后平均 vy 须为正（y 向下）。
        assertTrue("重力下坠后平均纵向速度须向下", meanVy > 0.0)
    }

    @Test
    fun `damping reduces speed across successive frames`() {
        val config = InkBurstParticlesConfig(gravityX = 0.0, gravityY = 0.0, damping = 0.5)
        val first = burstParticles(burst(count = 20, config = config))
        val second = burstParticles(InkBurstParticles.advance(
            BurstFrameSnapshot(1, first), DEFAULT_DT, config))
        val third = burstParticles(InkBurstParticles.advance(
            BurstFrameSnapshot(2, second), DEFAULT_DT, config))
        assertEquals(first.size, second.size)
        assertEquals(second.size, third.size)
        second.forEachIndexed { i, p -> assertTrue("阻尼下速率不得回升", p.speed <= first[i].speed + EPS) }
        third.forEachIndexed { i, p -> assertTrue("次帧速率继续不回升", p.speed <= second[i].speed + EPS) }
    }

    @Test
    fun `radius shrinks as remaining life drains`() {
        val config = InkBurstParticlesConfig(lifeSeconds = 0.6)
        val fresh = burstParticles(burst(count = 16, config = config))
        val later = advanceFrames(BurstFrameSnapshot(1, fresh), config, 20)
        assertTrue("推进后仍有存活粒子", later.particles.isNotEmpty())
        assertTrue("后期半径须小于新生半径", later.particles.first().radius < fresh.first().radius)
        assertTrue("半径不缩成负空芯", later.particles.all { it.radius > 0.0 })
    }

    @Test
    fun `concentration dilutes over the flight`() {
        val config = InkBurstParticlesConfig(lifeSeconds = 0.6)
        val fresh = burstParticles(burst(count = 16, config = config))
        val later = advanceFrames(BurstFrameSnapshot(1, fresh), config, 20)
        assertTrue("推进后仍有存活粒子", later.particles.isNotEmpty())
        assertTrue("后期浓度须低于出生浓度",
            later.particles.first().concentration < fresh.first().concentration)
    }

    @Test
    fun `slow particles settle into static stains`() {
        // 零重力 + 强阻尼 + 较高落地阈值：粒子泄到阈值以下转渍，速度锁零、位置冻结。
        val config = InkBurstParticlesConfig(
            gravityX = 0.0, gravityY = 0.0, damping = 0.2, settleSpeedThreshold = 12.0,
        )
        var outcome: InkBurstOutcome = burst(count = 20, config = config)
        var snapshot = BurstFrameSnapshot(1, burstParticles(outcome))
        repeat(40) {
            outcome = InkBurstParticles.advance(snapshot, DEFAULT_DT, config)
            if (outcome is InkBurstOutcome.Burst) snapshot = BurstFrameSnapshot(outcome.frame, outcome.particles)
        }
        val stains = snapshot.particles.filter { it.isStain }
        assertTrue("推进后至少形成一粒落地渍点", stains.isNotEmpty())
        stains.forEach { s ->
            assertEquals(0.0, s.vx, EPS)
            assertEquals(0.0, s.vy, EPS)
            assertEquals(0.0, s.speed, EPS)
        }
    }

    @Test
    fun `same seed replays the identical trajectory frame by frame`() {
        val first = burstParticles(burst(count = 24, seed = 42L))
        val second = burstParticles(burst(count = 24, seed = 42L))
        assertEquals(first.size, second.size)
        assertEquals(first, second)
    }

    @Test
    fun `request over the particle cap is hard truncated with dropped count`() {
        val config = InkBurstParticlesConfig(maxParticles = 10, minClusterCount = 2)
        val outcome = burst(count = 30, config = config)
        assertTrue("超上限须落 Capped 态", outcome is InkBurstOutcome.Capped)
        val capped = outcome as InkBurstOutcome.Capped
        assertEquals(10, capped.particles.size)
        assertEquals(20, capped.dropped)
        assertEquals(CappedReason.MAX_PARTICLES_TRUNCATED, capped.reason)
    }

    @Test
    fun `zero requested count is rejected outright`() {
        val outcome = burst(count = 0)
        assertTrue("粒数 0 须落 Fizzled 态", outcome is InkBurstOutcome.Fizzled)
        val fizzled = outcome as InkBurstOutcome.Fizzled
        assertEquals(FizzleReason.COUNT_NON_POSITIVE, fizzled.reason)
        assertTrue("拒入不产出占位粒子", fizzled.particles.isEmpty())
    }

    @Test
    fun `zero or non finite time step is rejected`() {
        val zeroDt = burst(count = 12, dt = 0.0)
        assertTrue("dt=0 须落 Fizzled 态", zeroDt is InkBurstOutcome.Fizzled)
        assertEquals(FizzleReason.TIME_STEP_NON_POSITIVE, (zeroDt as InkBurstOutcome.Fizzled).reason)

        val negativeDt = burst(count = 12, dt = -0.01)
        assertTrue("dt 为负须落 Fizzled 态", negativeDt is InkBurstOutcome.Fizzled)
        assertEquals(FizzleReason.TIME_STEP_NON_POSITIVE, (negativeDt as InkBurstOutcome.Fizzled).reason)

        val nanDt = burst(count = 12, dt = Double.NaN)
        assertTrue("dt 非有限须落 InsufficientData 态", nanDt is InkBurstOutcome.InsufficientData)
        assertEquals(InkBurstInsufficientReason.NON_FINITE_INPUT,
            (nanDt as InkBurstOutcome.InsufficientData).reason)
    }

    @Test
    fun `damping outside the legal interval is rejected`() {
        val tooHigh = burst(count = 12, config = InkBurstParticlesConfig(damping = 1.5))
        assertTrue("阻尼 >1 须落 Fizzled 态", tooHigh is InkBurstOutcome.Fizzled)
        assertEquals(FizzleReason.DAMPING_OUT_OF_RANGE, (tooHigh as InkBurstOutcome.Fizzled).reason)

        val tooLow = burst(count = 12, config = InkBurstParticlesConfig(damping = -0.2))
        assertTrue("阻尼为负须落 Fizzled 态", tooLow is InkBurstOutcome.Fizzled)
        assertEquals(FizzleReason.DAMPING_OUT_OF_RANGE, (tooLow as InkBurstOutcome.Fizzled).reason)
    }

    @Test
    fun `negative initial speed band is rejected`() {
        val config = InkBurstParticlesConfig(speedMainMin = -1.0, speedMainMax = 20.0)
        val outcome = burst(count = 12, config = config)
        assertTrue("初速为负须落 Fizzled 态", outcome is InkBurstOutcome.Fizzled)
        assertEquals(FizzleReason.NEGATIVE_INITIAL_SPEED, (outcome as InkBurstOutcome.Fizzled).reason)
    }

    @Test
    fun `capacity below the minimum cluster count is rejected`() {
        val config = InkBurstParticlesConfig(maxParticles = 1, minClusterCount = 4)
        val outcome = burst(count = 12, config = config)
        assertTrue("上限小于最小簇数须落 Fizzled 态", outcome is InkBurstOutcome.Fizzled)
        assertEquals(FizzleReason.CAPACITY_BELOW_MIN_CLUSTER,
            (outcome as InkBurstOutcome.Fizzled).reason)
    }

    @Test
    fun `zero direction vector is rejected`() {
        val outcome = burst(count = 12, dirX = 0.0, dirY = 0.0)
        assertTrue("零向量方向须落 Fizzled 态", outcome is InkBurstOutcome.Fizzled)
        assertEquals(FizzleReason.ZERO_DIRECTION, (outcome as InkBurstOutcome.Fizzled).reason)
    }

    @Test
    fun `different seeds diverge in the emitted trajectory`() {
        val first = burstParticles(burst(count = 24, seed = 1L))
        val second = burstParticles(burst(count = 24, seed = 2L))
        assertEquals(first.size, second.size)
        val diverged = first.zip(second).any { (a, b) ->
            a.x != b.x || a.y != b.y || a.vx != b.vx || a.vy != b.vy
        }
        assertTrue("异种子至少一粒粒子轨迹不同", diverged)
    }

    private companion object {
        /** 默认帧步长：16ms 一帧，与主线帧率口径一致。 */
        const val DEFAULT_DT: Double = 0.016
        /** 浮点比较容差：速度锁零 / 单调衰减判定用，避开浮点末位噪声误判。 */
        const val EPS: Double = 1e-9
    }
}
