package io.legado.app.core.graph.settle

import io.legado.app.core.graph.settle.stop.ConvergenceJudge
import io.legado.app.core.graph.settle.stop.ConvergenceOutcome
import io.legado.app.core.graph.settle.stop.DisplacementBudget
import io.legado.app.core.graph.settle.stop.MotionSample
import io.legado.app.core.graph.settle.stop.StepBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * stop 包单测：总位移阈值 / 步数上限 / 超限 capped 收敛标记。
 * 纯 JVM，只用 org.junit；浮点断言带容差；不引 Android、协程、随机、系统钟。
 */
class StopTest {

    private fun sample(index: Int, dx: Float, dy: Float) = MotionSample(index, dx, dy)

    @Test
    fun `位移样本长度按勾股累计`() {
        // 红点：长度漏算或分量口径错，总位移断言红。
        val samples = listOf(sample(0, 3f, 4f), sample(1, 0f, 2f))
        val budget = DisplacementBudget.total(samples)
        assertEquals(7f, budget.totalDisplacement, 1e-5f)
        assertEquals(2, budget.sampleCount)
    }

    @Test
    fun `空样本表总位移记零`() {
        // 红点：空表走除零或出 NaN，回执断言红。
        val budget = DisplacementBudget.total(emptyList())
        assertEquals(0f, budget.totalDisplacement, 1e-6f)
        assertEquals(0, budget.sampleCount)
    }

    @Test
    fun `总位移低于阈值判收敛反之继续`() {
        // 红点：阈值比较方向反了，两分支断言红。
        assertTrue(DisplacementBudget.isUnderThreshold(0.4f, threshold = 1f))
        assertFalse(DisplacementBudget.isUnderThreshold(2f, threshold = 1f))
    }

    @Test
    fun `displacement equal to threshold counts as under`() {
        // 主件口径为严格小于（total < threshold），等值样本未达阈值以下，判继续迭代，不算 under。
        assertFalse(DisplacementBudget.isUnderThreshold(1f, threshold = 1f))
    }

    @Test
    fun `负阈值回落零口径`() {
        // 红点：负阈值未兜底，比较结果断言红。
        assertFalse(DisplacementBudget.isUnderThreshold(0.1f, threshold = -3f))
    }

    @Test
    fun `步数未用尽剩余步数正确`() {
        // 红点：剩余步数算错或 exhausted 标记反了，回执断言红。
        val ledger = StepBudget.evaluate(step = 10, maxSteps = 20)
        assertFalse(ledger.exhausted)
        assertEquals(10, ledger.remaining)
        assertEquals(20, ledger.maxSteps)
    }

    @Test
    fun `步数用尽标记耗尽剩余记零`() {
        // 红点：用尽未判 exhausted 或剩余非零，断言红。
        val ledger = StepBudget.evaluate(step = 20, maxSteps = 20)
        assertTrue(ledger.exhausted)
        assertEquals(0, ledger.remaining)
        assertTrue(StepBudget.exhausted(20, 20))
    }

    @Test
    fun `步数上限非正回落默认值`() {
        // 红点：非正上限直接除零或记 0，默认上限断言红。
        val ledger = StepBudget.evaluate(step = 0, maxSteps = -5)
        assertEquals(StepBudget.DEFAULT_MAX_STEPS, ledger.maxSteps)
        assertFalse(ledger.exhausted)
    }

    @Test
    fun `位移达标正常收敛 capped 为假`() {
        // 红点：达标态误标 capped 或判成继续，结论类型与标记断言红。
        val outcome = ConvergenceJudge.judge(
            samples = listOf(sample(0, 0.1f, 0f)),
            step = 3,
            maxSteps = 500,
            threshold = 1f,
            nowMs = 1765000000000L,
        )
        assertTrue(outcome is ConvergenceOutcome.Converged)
        assertFalse((outcome as ConvergenceOutcome.Converged).capped)
        assertEquals(3, outcome.stepsUsed)
    }

    @Test
    fun `步数超限按已收敛返回并标记 capped`() {
        // 红点：超限仍判继续，或 capped 未打标，结论断言红。
        val outcome = ConvergenceJudge.judge(
            samples = listOf(sample(0, 5f, 5f)),
            step = 20,
            maxSteps = 20,
            threshold = 1f,
            nowMs = 0L,
        )
        assertTrue(outcome is ConvergenceOutcome.Converged)
        assertTrue((outcome as ConvergenceOutcome.Converged).capped)
    }

    @Test
    fun `位移未达标且步数有余判继续`() {
        // 红点：微动误判收敛，或剩余步数漏算，结论与剩余断言红。
        val outcome = ConvergenceJudge.judge(
            samples = listOf(sample(0, 3f, 4f)),
            step = 5,
            maxSteps = 20,
            threshold = 1f,
            nowMs = 0L,
        )
        assertTrue(outcome is ConvergenceOutcome.StillRunning)
        assertEquals(15, (outcome as ConvergenceOutcome.StillRunning).remainingSteps)
    }

    @Test
    fun `NaN 分量样本按零长度不计入总位移`() {
        // 红点：NaN 传播进总位移导致误判收敛，预算断言红。
        val budget = DisplacementBudget.total(listOf(sample(0, Float.NaN, 2f)))
        assertEquals(0f, budget.totalDisplacement, 1e-6f)
    }

    @Test
    fun `判定留痕回写步数位移 capped 与时刻`() {
        // 红点：留痕丢 capped/nowMs，回执断言红。
        val outcome = ConvergenceJudge.judge(
            samples = emptyList(),
            step = 0,
            maxSteps = 20,
            threshold = 1f,
            nowMs = 1765000000000L,
        )
        val trace = ConvergenceJudge.trace(outcome, nowMs = 1765000000000L)
        assertFalse(trace.capped)
        assertEquals(0, trace.stepsUsed)
        assertEquals(1765000000000L, trace.nowMs)
    }
}
