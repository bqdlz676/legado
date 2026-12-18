package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帧预算守护单测。阈值口径：targetFps=55 → 超重阈值 ≈18.18ms，回稳阈值 ≈14.55ms；
 * 12ms 算回稳、24ms 算超重、16ms 落在灰区。
 */
class SandboxFrameBudgetTest {

    @Test
    fun `初始档位FULL且无样本时分位为0`() {
        val budget = SandboxFrameBudget()
        assertEquals(SandboxQualityTier.FULL, budget.tier)
        assertEquals(0, budget.sampleCount)
        assertEquals(0f, budget.p50Ms, 1e-3f)
        assertEquals(0f, budget.p90Ms, 1e-3f)
    }

    @Test
    fun `三十帧十二毫秒仍保持FULL`() {
        val budget = SandboxFrameBudget()
        repeat(30) { budget.record(12) }
        assertEquals(SandboxQualityTier.FULL, budget.tier)
        assertEquals(12f, budget.p50Ms, 1e-3f)
        assertEquals(30, budget.sampleCount)
    }

    @Test
    fun `连续八帧超重降一档且粒子未削减`() {
        val budget = SandboxFrameBudget()
        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
        assertEquals(1, budget.tier.level)
        assertFalse(budget.particlesReduced())
        assertFalse(budget.meshReduced())
        assertFalse(budget.labelsReduced())
        assertFalse(budget.fogEnabled())
    }

    @Test
    fun `两轮超重再降一档并削减粒子`() {
        val budget = SandboxFrameBudget()
        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_PARTICLE, budget.tier)
        assertTrue(budget.particlesReduced())
        assertFalse(budget.meshReduced())
    }

    @Test
    fun `一直超重到最低档不再越界`() {
        val budget = SandboxFrameBudget()
        repeat(40) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_LABEL, budget.tier)
        assertEquals(4, budget.tier.level)
    }

    @Test
    fun `单帧尖峰不误降`() {
        val budget = SandboxFrameBudget()
        repeat(7) { budget.record(12) }
        budget.record(200)
        assertEquals(SandboxQualityTier.FULL, budget.tier)
    }

    @Test
    fun `降档后连续一百二十帧达标升一档`() {
        val budget = SandboxFrameBudget()
        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
        repeat(120) { budget.record(12) }
        assertEquals(SandboxQualityTier.FULL, budget.tier)
    }

    @Test
    fun `一百一十九帧达标不升档`() {
        val budget = SandboxFrameBudget()
        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
        repeat(119) { budget.record(12) }
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
    }

    @Test
    fun `零帧与负帧被丢弃`() {
        val budget = SandboxFrameBudget()
        budget.record(0)
        budget.record(-1)
        budget.record(-5)
        assertEquals(0, budget.sampleCount)
        assertEquals(0f, budget.p50Ms, 1e-3f)
        assertEquals(0f, budget.p90Ms, 1e-3f)
    }

    @Test
    fun `一到三十序列分位取值正确`() {
        val budget = SandboxFrameBudget()
        for (i in 1..30) budget.record(i.toLong())
        // n=30：p50 rank=14.5 → 插值 15.5；p90 rank=26.1 → 插值 27.1。
        assertEquals(15.5f, budget.p50Ms, 1e-3f)
        assertEquals(27.1f, budget.p90Ms, 1e-3f)
    }

    @Test
    fun `环形缓冲滚过两轮样本数仍等于窗口长度`() {
        val budget = SandboxFrameBudget()
        repeat(60) { budget.record(12) }
        assertEquals(30, budget.sampleCount)
    }

    @Test
    fun `reset后回FULL且样本清零`() {
        val budget = SandboxFrameBudget()
        repeat(8) { budget.record(24) }
        repeat(10) { budget.record(12) }
        budget.reset()
        assertEquals(SandboxQualityTier.FULL, budget.tier)
        assertEquals(0, budget.sampleCount)
        assertEquals(0f, budget.p50Ms, 1e-3f)
        assertEquals(0f, budget.p90Ms, 1e-3f)
    }

    @Test
    fun `网格步长随档位HIGH到MID到LOW`() {
        assertEquals(SandboxConfig.TERRAIN_MESH_STEPS_HIGH, SandboxQualityTier.FULL.meshSteps)
        assertEquals(SandboxConfig.TERRAIN_MESH_STEPS_MID, SandboxQualityTier.LIGHT_MESH.meshSteps)
        assertEquals(SandboxConfig.TERRAIN_MESH_STEPS_LOW, SandboxQualityTier.LIGHT_LABEL.meshSteps)
        assertEquals(28, SandboxQualityTier.FULL.meshSteps)
        assertEquals(20, SandboxQualityTier.LIGHT_MESH.meshSteps)
        assertEquals(14, SandboxQualityTier.LIGHT_LABEL.meshSteps)
    }

    @Test
    fun `四层开关各档位取值表正确`() {
        val budget = SandboxFrameBudget()

        // FULL：雾开，粒子 / 网格 / 标注均未削。
        assertTrue(budget.fogEnabled())
        assertFalse(budget.particlesReduced())
        assertFalse(budget.meshReduced())
        assertFalse(budget.labelsReduced())

        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
        assertFalse(budget.fogEnabled())
        assertFalse(budget.particlesReduced())
        assertFalse(budget.meshReduced())
        assertFalse(budget.labelsReduced())

        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_PARTICLE, budget.tier)
        assertTrue(budget.particlesReduced())
        assertFalse(budget.meshReduced())
        assertFalse(budget.labelsReduced())

        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_MESH, budget.tier)
        assertTrue(budget.particlesReduced())
        assertTrue(budget.meshReduced())
        assertFalse(budget.labelsReduced())

        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_LABEL, budget.tier)
        assertTrue(budget.particlesReduced())
        assertTrue(budget.meshReduced())
        assertTrue(budget.labelsReduced())
    }

    @Test
    fun `无效样本不打断连续超重计数`() {
        val budget = SandboxFrameBudget()
        repeat(7) { budget.record(24) }
        budget.record(0)
        budget.record(-3)
        budget.record(24)
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
    }

    @Test
    fun `灰区帧不触发升降`() {
        val budget = SandboxFrameBudget()
        // 初始 FULL：20 帧灰区帧（16ms）既不超重也未回稳，档位不动。
        repeat(20) { budget.record(16) }
        assertEquals(SandboxQualityTier.FULL, budget.tier)

        // 先降到 LIGHT_FOG，再喂灰区帧：calmStreak 被清零，不升档。
        repeat(8) { budget.record(24) }
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
        repeat(20) { budget.record(16) }
        assertEquals(SandboxQualityTier.LIGHT_FOG, budget.tier)
    }
}
