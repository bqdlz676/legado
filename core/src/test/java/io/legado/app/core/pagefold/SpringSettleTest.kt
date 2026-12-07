package io.legado.app.core.pagefold

import io.legado.app.core.pagefold.springsettle.RestRule
import io.legado.app.core.pagefold.springsettle.SpringDecay
import io.legado.app.core.pagefold.springsettle.SpringOvershoot
import io.legado.app.core.pagefold.springsettle.SpringSpec
import io.legado.app.core.pagefold.springsettle.SpringPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 临界阻尼参数 / 衰减求值 / 判停 / 过冲抑制单测（纯 JVM，只用 org.junit + Assert.*，浮点带容差）。
 *
 * 覆盖口径：临界 / 欠阻尼比与态；非法参数；固有频率；零增量回初相位；临界衰减向零收；
 * 负时长拒入；双阈值到位；运动中；步数触顶兜底；非法规则；穿越计数；反向峰值；峰值超限
 * 钳回；非法上限拒查。
 */
class SpringSettleTest {

    @Test
    fun `critical spec has ratio one and critical state`() {
        val spec = SpringSpec(stiffness = 1.0, damping = 2.0, mass = 1.0)
        assertTrue(spec.valid)
        assertEquals(1.0, spec.dampingRatio, 1e-9)
        assertEquals(SpringSpec.State.CRITICAL, spec.state)
    }

    @Test
    fun `underdamped spec ratio below one`() {
        val spec = SpringSpec(stiffness = 1.0, damping = 1.0, mass = 1.0)
        assertEquals(0.5, spec.dampingRatio, 1e-9)
        assertEquals(SpringSpec.State.UNDERDAMPED, spec.state)
    }

    @Test
    fun `invalid mass yields invalid state and nan ratio`() {
        val spec = SpringSpec(stiffness = 1.0, damping = 1.0, mass = -1.0)
        assertFalse(spec.valid)
        assertEquals(SpringSpec.State.INVALID, spec.state)
        assertTrue(spec.dampingRatio.isNaN())
    }

    @Test
    fun `natural freq derives from stiffness over mass`() {
        val spec = SpringSpec(stiffness = 4.0, damping = 4.0, mass = 1.0)
        assertEquals(2.0, spec.naturalFreq, 1e-12)
        assertEquals(4.0, spec.criticalDamping, 1e-12)
    }

    @Test
    fun `decay at zero dt returns initial phase`() {
        val spec = SpringSpec(stiffness = 1.0, damping = 2.0, mass = 1.0)
        val frame = SpringDecay.evaluate(spec, x0 = 1.0, v0 = 0.0, dtMs = 0L)
        assertTrue(frame.valid)
        assertEquals(1.0, frame.phase.x, 1e-12)
        assertEquals(0.0, frame.phase.v, 1e-12)
    }

    @Test
    fun `critical decay shrinks displacement toward zero`() {
        val spec = SpringSpec(stiffness = 1.0, damping = 2.0, mass = 1.0)
        val frame = SpringDecay.evaluate(spec, x0 = 1.0, v0 = 0.0, dtMs = 1000L)
        assertTrue(frame.valid)
        assertTrue(frame.criticalAligned)
        assertTrue(frame.phase.x < 1.0)
        assertTrue(frame.phase.x > 0.0)
    }

    @Test
    fun `decay rejects negative dt`() {
        val spec = SpringSpec(stiffness = 1.0, damping = 2.0, mass = 1.0)
        val frame = SpringDecay.evaluate(spec, x0 = 1.0, v0 = 0.0, dtMs = -5L)
        assertFalse(frame.valid)
        assertEquals(0.0, frame.phase.x, 1e-12)
    }

    @Test
    fun `rest verdict rested when both thresholds inside`() {
        val verdict = RestRule.DEFAULT.verdict(SpringPhase(0.0005, 0.0005), steps = 10)
        assertEquals(RestRule.Verdict.RESTED, verdict)
    }

    @Test
    fun `rest verdict active while moving`() {
        val verdict = RestRule.DEFAULT.verdict(SpringPhase(0.5, 0.5), steps = 10)
        assertEquals(RestRule.Verdict.ACTIVE, verdict)
    }

    @Test
    fun `rest verdict capped after max steps fallback`() {
        val rule = RestRule(dispTol = 0.01, velTol = 0.01, maxSteps = 30)
        val verdict = rule.verdict(SpringPhase(0.4, 0.3), steps = 30)
        assertEquals(RestRule.Verdict.CAPPED, verdict)
    }

    @Test
    fun `rest invalid rule yields invalid verdict`() {
        val rule = RestRule(dispTol = 0.0, velTol = 0.01, maxSteps = 30)
        assertFalse(rule.valid)
        val verdict = rule.verdict(SpringPhase(0.0, 0.0), steps = 1)
        assertEquals(RestRule.Verdict.INVALID, verdict)
    }

    @Test
    fun `overshoot counts crossings and reverse peak`() {
        val samples = listOf(SpringPhase(1.0, 0.0), SpringPhase(-0.5, 0.0), SpringPhase(0.4, 0.0))
        val report = SpringOvershoot.measure(initialX = 1.0, samples = samples, reverseCap = 1.0)
        assertTrue(report.valid)
        assertEquals(2, report.crossings)
        assertEquals(0.5, report.maxReverse, 1e-12)
        assertFalse(report.suppressed)
    }

    @Test
    fun `overshoot caps reverse peak and flags suppression`() {
        val samples = listOf(SpringPhase(-0.6, 0.0))
        val report = SpringOvershoot.measure(initialX = 1.0, samples = samples, reverseCap = 0.3)
        assertTrue(report.suppressed)
        assertEquals(0.3, report.maxReverse, 1e-12)
    }

    @Test
    fun `overshoot rejects negative cap`() {
        val samples = listOf(SpringPhase(-0.6, 0.0))
        val report = SpringOvershoot.measure(initialX = 1.0, samples = samples, reverseCap = -0.1)
        assertFalse(report.valid)
        assertEquals(0, report.crossings)
        assertEquals(0.0, report.maxReverse, 1e-12)
    }

    @Test
    fun `overshoot empty samples stay at rest`() {
        val report = SpringOvershoot.measure(initialX = 1.0, samples = emptyList(), reverseCap = 1.0)
        assertTrue(report.valid)
        assertEquals(0, report.crossings)
        assertEquals(0.0, report.maxReverse, 1e-12)
    }
}
