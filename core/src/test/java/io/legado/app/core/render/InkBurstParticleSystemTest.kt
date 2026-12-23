package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨爆粒子内核单测：主路径（发射推进 / 到期回收 / 饱和淘汰）+ 边界（容量 0 / 非有限 /
 * 负步长 / 零方向 / 超大批次 / 负寿命）+ 机制项（确定性同种子复现 / 异种子发散 /
 * 空池 Idle / 槽位复用不泄漏计数 / 拒入不改池）。
 */
class InkBurstParticleSystemTest {

    private fun spec(
        count: Int = 8,
        dirX: Double = 1.0,
        dirY: Double = 0.0,
        originX: Double = 0.0,
        originY: Double = 0.0,
        spread: Double = 0.5,
        speedMin: Double = 20.0,
        speedMax: Double = 40.0,
        lifeMin: Double = 2.0,
        lifeMax: Double = 3.0,
        sizeMin: Double = 1.0,
        sizeMax: Double = 2.0,
    ) = InkBurstSpec(
        originX, originY, dirX, dirY, spread, count,
        speedMin, speedMax, lifeMin, lifeMax, sizeMin, sizeMax,
    )

    private fun advancedSnapshot(result: InkBurstStepResult): InkBurstSnapshot =
        (result as InkBurstStepResult.Advanced).snapshot

    @Test
    fun `emit then advanced snapshot holds finite moving particles`() {
        val system = InkBurstParticleSystem(seed = 7L)

        val first = system.step(DT, spec(count = 10))
        assertTrue(first is InkBurstStepResult.Advanced)
        val snap = advancedSnapshot(first)
        assertEquals(10, snap.aliveCount)
        assertEquals(10, snap.particles.size)
        assertTrue(snap.particles.all {
            it.x.isFinite() && it.y.isFinite() &&
                it.vx.isFinite() && it.vy.isFinite() && it.size > 0.0
        })

        // 主方向 +x：再推一帧，首粒 x 必须离开原点。
        val second = system.step(DT)
        val snap2 = advancedSnapshot(second)
        assertTrue(snap2.particles.first().x > 0.0)
    }

    @Test
    fun `expired particles recycle and pool drains to idle`() {
        val system = InkBurstParticleSystem(seed = 3L)
        system.step(DT, spec(count = 6, lifeMin = 0.1, lifeMax = 0.1))

        var last: InkBurstStepResult = InkBurstStepResult.Idle
        repeat(20) { last = system.step(DT) }

        assertTrue(last is InkBurstStepResult.Idle)
    }

    @Test
    fun `saturated oldest eviction reports dropped and keeps new batch`() {
        val config = InkBurstConfig(capacity = 6)
        val system = InkBurstParticleSystem(seed = 11L, config = config)
        system.step(DT, spec(count = 6))

        val second = system.step(DT, spec(count = 6))
        assertTrue(second is InkBurstStepResult.Saturated)
        val saturated = second as InkBurstStepResult.Saturated
        assertEquals(6, saturated.emitted)
        assertEquals(6, saturated.dropped)
        assertEquals(6, saturated.snapshot.aliveCount)
        // OLDEST：第一批 id 1..6 全被顶掉，幸存者为第二批 id 7..12。
        assertTrue(saturated.snapshot.particles.all { it.id > 6 })
    }

    @Test
    fun `farthest policy evicts particles distant from burst origin`() {
        val config = InkBurstConfig(capacity = 6, eviction = EvictionPolicy.FARTHEST)
        val system = InkBurstParticleSystem(seed = 13L, config = config)
        system.step(DT, spec(count = 6, originX = 0.0))

        val second = system.step(DT, spec(count = 6, originX = 100.0))
        assertTrue(second is InkBurstStepResult.Saturated)
        val saturated = second as InkBurstStepResult.Saturated
        assertEquals(6, saturated.dropped)
        // 第一批聚在原点附近，距新爆墨原点 (100,0) 最远，应被全部顶掉。
        assertTrue(saturated.snapshot.particles.all { it.id > 6 })
    }

    @Test
    fun `capacity zero rejects every step`() {
        val system = InkBurstParticleSystem(seed = 1L, config = InkBurstConfig(capacity = 0))

        val withBurst = system.step(DT, spec(count = 4))
        assertTrue(withBurst is InkBurstStepResult.Rejected)
        assertEquals(InkBurstSystemRejectionReason.CAPACITY_ZERO, (withBurst as InkBurstStepResult.Rejected).reason)

        val withoutBurst = system.step(DT)
        assertEquals(InkBurstSystemRejectionReason.CAPACITY_ZERO,
            (withoutBurst as InkBurstStepResult.Rejected).reason)
    }

    @Test
    fun `non finite input rejected`() {
        val system = InkBurstParticleSystem(seed = 2L)

        val nanOrigin = system.step(DT, spec(originX = Double.NaN))
        assertEquals(InkBurstSystemRejectionReason.NON_FINITE_INPUT,
            (nanOrigin as InkBurstStepResult.Rejected).reason)

        val infSpeed = system.step(DT, spec(speedMax = Double.POSITIVE_INFINITY))
        assertEquals(InkBurstSystemRejectionReason.NON_FINITE_INPUT,
            (infSpeed as InkBurstStepResult.Rejected).reason)
    }

    @Test
    fun `zero negative or non finite time step rejected`() {
        val system = InkBurstParticleSystem(seed = 4L)

        assertEquals(InkBurstSystemRejectionReason.TIME_STEP_INVALID,
            (system.step(0.0, spec()) as InkBurstStepResult.Rejected).reason)
        assertEquals(InkBurstSystemRejectionReason.TIME_STEP_INVALID,
            (system.step(-0.05, spec()) as InkBurstStepResult.Rejected).reason)
        assertEquals(InkBurstSystemRejectionReason.TIME_STEP_INVALID,
            (system.step(Double.NaN, spec()) as InkBurstStepResult.Rejected).reason)
    }

    @Test
    fun `zero direction vector rejected`() {
        val system = InkBurstParticleSystem(seed = 5L)

        val result = system.step(DT, spec(dirX = 0.0, dirY = 0.0))
        assertTrue(result is InkBurstStepResult.Rejected)
        assertEquals(InkBurstSystemRejectionReason.ZERO_DIRECTION,
            (result as InkBurstStepResult.Rejected).reason)
    }

    @Test
    fun `same seed replays identical snapshots frame by frame`() {
        fun run(seed: Long): List<InkBurstSnapshot> {
            val sys = InkBurstParticleSystem(seed = seed)
            val out = ArrayList<InkBurstSnapshot>()
            out.add(advancedSnapshot(sys.step(DT, spec(count = 12))))
            repeat(3) { out.add(advancedSnapshot(sys.step(DT))) }
            return out
        }

        val firstRun = run(42L)
        val secondRun = run(42L)
        assertEquals(firstRun.size, secondRun.size)
        for (i in firstRun.indices) {
            assertEquals(firstRun[i], secondRun[i])
        }
    }

    @Test
    fun `different seed produces a different first snapshot`() {
        val systemA = InkBurstParticleSystem(seed = 1L)
        val systemB = InkBurstParticleSystem(seed = 999L)

        val snapA = advancedSnapshot(systemA.step(DT, spec(count = 24)))
        val snapB = advancedSnapshot(systemB.step(DT, spec(count = 24)))

        assertFalse(snapA == snapB)
        val someParticleDiffers = snapA.particles.zip(snapB.particles).any { (a, b) ->
            a.vx != b.vx || a.vy != b.vy
        }
        assertTrue(someParticleDiffers)
    }

    @Test
    fun `empty pool without burst returns idle`() {
        val system = InkBurstParticleSystem(seed = 8L)

        assertTrue(system.step(DT) is InkBurstStepResult.Idle)
    }

    @Test
    fun `oversized batch rejected`() {
        val config = InkBurstConfig(maxBatch = 16)
        val system = InkBurstParticleSystem(seed = 9L, config = config)

        val result = system.step(DT, spec(count = 20))
        assertTrue(result is InkBurstStepResult.Rejected)
        assertEquals(InkBurstSystemRejectionReason.BATCH_OVERSIZED,
            (result as InkBurstStepResult.Rejected).reason)
    }

    @Test
    fun `negative lifetime rejected`() {
        val system = InkBurstParticleSystem(seed = 10L)

        val result = system.step(DT, spec(lifeMin = -0.1, lifeMax = 1.0))
        assertTrue(result is InkBurstStepResult.Rejected)
        assertEquals(InkBurstSystemRejectionReason.NEGATIVE_LIFETIME,
            (result as InkBurstStepResult.Rejected).reason)
    }

    @Test
    fun `recycled slots do not leak alive count after refill`() {
        val config = InkBurstConfig(capacity = 8)
        val system = InkBurstParticleSystem(seed = 12L, config = config)
        system.step(DT, spec(count = 8, lifeMin = 0.05, lifeMax = 0.05))
        repeat(10) { system.step(DT) }

        val refill = system.step(DT, spec(count = 8))
        assertTrue(refill is InkBurstStepResult.Advanced)
        val snap = (refill as InkBurstStepResult.Advanced).snapshot
        assertEquals(8, snap.aliveCount)
        // 旧粒子已到期回收，二次接纳走槽位复用，不应再触发饱和淘汰。
        assertFalse(refill is InkBurstStepResult.Saturated)
    }

    @Test
    fun `rejected burst does not mutate existing pool`() {
        val system = InkBurstParticleSystem(seed = 14L)
        system.step(DT, spec(count = 4))
        val before = advancedSnapshot(system.step(DT)).aliveCount

        val bad = system.step(DT, spec(originX = Double.NaN))
        assertTrue(bad is InkBurstStepResult.Rejected)

        val after = advancedSnapshot(system.step(DT)).aliveCount
        assertEquals(before, after)
        assertEquals(4, after)
    }

    private companion object {
        /** 单帧步长（秒）：按 60fps 推演，测试不绑定真实渲染帧率。 */
        const val DT: Double = 1.0 / 60.0
    }
}
