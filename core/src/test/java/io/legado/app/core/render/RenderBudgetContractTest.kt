package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 渲染预算与降帧决策契约单测（纯 JVM）：稳定态 / 单帧慢 / 连续慢 / 降档次序 /
 * 连续达标恢复 / 六类边界拒入 / 档位递减 / 确定性 / 两例抖动抑制。
 */
class RenderBudgetContractTest {

    private val tier = RenderBudgetContract.DeviceTier.HIGH
    private val fps = 60
    private val window = 8

    private fun load(
        particleLayers: Int = 2,
        frostedLayers: Int = 1,
        sweepLayers: Int = 1,
        noiseLayers: Int = 3,
    ) = RenderBudgetContract.EffectLoad(particleLayers, frostedLayers, sweepLayers, noiseLayers)

    private fun evaluate(
        samples: List<Double>,
        tier: RenderBudgetContract.DeviceTier? = this.tier,
        targetFps: Int = fps,
        windowSize: Int = window,
        load: RenderBudgetContract.EffectLoad = load(),
        level: Int = 0,
        slowStreak: Int = 0,
        healthyStreak: Int = 0,
    ): RenderBudgetContract.BudgetOutcome = RenderBudgetContract.Contract.evaluate(
        samples, tier, targetFps, windowSize, load, level, slowStreak, healthyStreak,
    ).outcome

    private fun budgeted(outcome: RenderBudgetContract.BudgetOutcome):
        RenderBudgetContract.BudgetOutcome.Budgeted {
        assertTrue(outcome is RenderBudgetContract.BudgetOutcome.Budgeted)
        return outcome as RenderBudgetContract.BudgetOutcome.Budgeted
    }

    private fun degraded(outcome: RenderBudgetContract.BudgetOutcome):
        RenderBudgetContract.BudgetOutcome.Degraded {
        assertTrue(outcome is RenderBudgetContract.BudgetOutcome.Degraded)
        return outcome as RenderBudgetContract.BudgetOutcome.Degraded
    }

    private fun insufficient(outcome: RenderBudgetContract.BudgetOutcome):
        RenderBudgetContract.BudgetOutcome.InsufficientData {
        assertTrue(outcome is RenderBudgetContract.BudgetOutcome.InsufficientData)
        return outcome as RenderBudgetContract.BudgetOutcome.InsufficientData
    }

    @Test
    fun `stable baseline allocates full tier budget`() {
        // 高档主路径：12ms 健康帧，基线满档、磨砂与扫光全开。
        val tracker = RenderBudgetTracker(tier = tier, targetFps = fps, windowSize = window)
        repeat(3) { tracker.record(12.0, load()) }
        val budget = budgeted(tracker.record(12.0, load())).budget

        assertEquals(128, budget.particleCap)
        assertTrue(budget.frostedEnabled)
        assertEquals(3, budget.noiseLayers)
        assertTrue(budget.sweepLightEnabled)
        assertEquals(60, budget.targetFps)
        assertEquals(0, budget.degradedLevel)
        assertTrue(budget.frameTimeBudgetMs > 0.0)
    }

    @Test
    fun `single slow frame does not downgrade`() {
        // 单帧毛刺夹在健康帧之间：防抖计数被打断，仍落基线。
        val tracker = RenderBudgetTracker(tier = tier, targetFps = fps, windowSize = window)
        tracker.record(12.0, load())
        tracker.record(12.0, load())
        tracker.record(25.0, load())
        tracker.record(12.0, load())
        val budget = budgeted(tracker.record(12.0, load())).budget

        assertTrue(budget.frostedEnabled)
        assertEquals(128, budget.particleCap)
        assertEquals(0, budget.degradedLevel)
    }

    @Test
    fun `consecutive slow frames degrade to level one`() {
        // 连续三帧 25ms 超预算：第三帧触发 L1 降级。
        val tracker = RenderBudgetTracker(tier = tier, targetFps = fps, windowSize = window)
        tracker.record(25.0, load())
        tracker.record(25.0, load())
        val outcome = degraded(tracker.record(25.0, load()))

        assertEquals(1, outcome.budget.degradedLevel)
        assertFalse(outcome.budget.frostedEnabled)
        assertTrue(outcome.reasons.contains(RenderBudgetContract.DegradationReason.FROSTED_DISABLED))
    }

    @Test
    fun `downgrade order disables frosted before cutting particles`() {
        // 次序钉死：L1 只关磨砂、粒子留 0.8；L2 才把粒子砍到 0.5。
        val tracker = RenderBudgetTracker(tier = tier, targetFps = fps, windowSize = window)
        repeat(3) { tracker.record(25.0, load()) }
        val l1 = degraded(tracker.record(12.0, load()))

        assertEquals(listOf(RenderBudgetContract.DegradationReason.FROSTED_DISABLED), l1.reasons)
        assertFalse(l1.budget.frostedEnabled)
        assertEquals(102, l1.budget.particleCap)
        assertTrue(l1.budget.particleCap > 128 * 0.5)

        repeat(3) { tracker.record(25.0, load()) }
        val l2 = degraded(tracker.record(12.0, load()))

        assertEquals(RenderBudgetContract.DegradationReason.PARTICLE_CUT, l2.reasons[1])
        assertEquals(64, l2.budget.particleCap)
        assertTrue(l2.budget.particleCap < l1.budget.particleCap)
    }

    @Test
    fun `recovery needs consecutive healthy frames`() {
        // 降级后前两帧健康只累计计数，第三帧达标才回升到 Stable。
        val tracker = RenderBudgetTracker(tier = tier, targetFps = fps, windowSize = window)
        repeat(3) { tracker.record(25.0, load()) }
        degraded(tracker.record(12.0, load()))

        tracker.record(12.0, load())
        val second = tracker.record(12.0, load())
        assertTrue(second is RenderBudgetContract.BudgetOutcome.Degraded)

        val third = tracker.record(12.0, load())
        assertTrue(third is RenderBudgetContract.BudgetOutcome.Stable)
        assertEquals(0, (third as RenderBudgetContract.BudgetOutcome.Stable).budget.degradedLevel)
    }

    @Test
    fun `empty samples are rejected`() {
        val rejected = insufficient(evaluate(samples = emptyList()))
        assertTrue(rejected.reason.contains("采样为空"))
    }

    @Test
    fun `non finite frame times are rejected`() {
        // NaN 与 ±Infinity 逐条独立拒入，不参与中位数 / 余量比较。
        assertTrue(evaluate(samples = listOf(Double.NaN, 12.0)) is
            RenderBudgetContract.BudgetOutcome.InsufficientData)
        assertTrue(evaluate(samples = listOf(Double.POSITIVE_INFINITY, 12.0)) is
            RenderBudgetContract.BudgetOutcome.InsufficientData)
        assertTrue(evaluate(samples = listOf(Double.NEGATIVE_INFINITY, 12.0)) is
            RenderBudgetContract.BudgetOutcome.InsufficientData)
    }

    @Test
    fun `zero window size is rejected`() {
        val rejected = insufficient(evaluate(samples = listOf(12.0), windowSize = 0))
        assertTrue(rejected.reason.contains("窗口"))
    }

    @Test
    fun `zero target fps is rejected`() {
        val rejected = insufficient(evaluate(samples = listOf(12.0), targetFps = 0))
        assertTrue(rejected.reason.contains("帧率"))
    }

    @Test
    fun `unknown device tier is rejected`() {
        val rejected = insufficient(evaluate(samples = listOf(12.0), tier = null))
        assertTrue(rejected.reason.contains("档位"))
    }

    @Test
    fun `particle cap decreases along device tiers`() {
        // 基线粒子上限随高 → 中 → 低单调递减，逐档钉死剖面表。
        val high = budgeted(evaluate(samples = listOf(12.0), tier = RenderBudgetContract.DeviceTier.HIGH)).budget
        val medium = budgeted(evaluate(samples = listOf(12.0), tier = RenderBudgetContract.DeviceTier.MEDIUM)).budget
        val low = budgeted(evaluate(samples = listOf(12.0), tier = RenderBudgetContract.DeviceTier.LOW)).budget

        assertEquals(128, high.particleCap)
        assertEquals(80, medium.particleCap)
        assertEquals(48, low.particleCap)
        assertTrue(high.particleCap > medium.particleCap && medium.particleCap > low.particleCap)
    }

    @Test
    fun `same input sequence yields identical budget`() {
        // 确定性：两个独立跟踪器吃同一序列，逐帧结果逐项相等。
        val first = RenderBudgetTracker(tier = tier, targetFps = fps, windowSize = window)
        val second = RenderBudgetTracker(tier = tier, targetFps = fps, windowSize = window)
        val sequence = listOf(12.0, 14.0, 25.0, 12.0, 13.0, 25.0, 12.0, 12.0)
        sequence.forEach { first.record(it, load()) }
        sequence.forEach { second.record(it, load()) }

        assertEquals(first.record(12.0, load()), second.record(12.0, load()))
    }

    @Test
    fun `alternating jitter never reaches slow streak`() {
        // 抖动抑制例一：快慢交替，慢计数每次被健康帧清零，达不到连续慢阈值。
        val tracker = RenderBudgetTracker(tier = tier, targetFps = fps, windowSize = window)
        repeat(5) {
            tracker.record(25.0, load())
            tracker.record(12.0, load())
        }
        val budget = budgeted(tracker.record(12.0, load())).budget

        assertTrue(budget.frostedEnabled)
        assertEquals(0, budget.degradedLevel)
    }

    @Test
    fun `two slow frames under threshold keep baseline`() {
        // 抖动抑制例二：既有慢计数 1 再叠一帧慢，累计 2 未达 SLOW_STREAK=3。
        val budget = budgeted(evaluate(samples = listOf(25.0, 25.0), slowStreak = 1)).budget
        assertTrue(budget.frostedEnabled)
        assertEquals(128, budget.particleCap)
        assertEquals(0, budget.degradedLevel)
    }

    @Test
    fun `negative effect layer count is rejected`() {
        // 层数为负属调用方计数错误；0 是合法的「无此层」，负数拒入。
        val rejected = insufficient(evaluate(samples = listOf(12.0), load = load(particleLayers = -1)))
        assertTrue(rejected.reason.contains("层数为负"))
    }
}
