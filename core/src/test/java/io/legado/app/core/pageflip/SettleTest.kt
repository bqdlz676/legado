package io.legado.app.core.pageflip

import io.legado.app.core.pageflip.settle.ArrivalRule
import io.legado.app.core.pageflip.settle.SettleDamping
import io.legado.app.core.pageflip.settle.SettlePhase
import io.legado.app.core.pageflip.settle.SettleTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 惯性收敛单测（纯 JVM，只用 org.junit + Assert.*，浮点带容差）。
 *
 * 覆盖口径：阻尼三态与阻尼比；非法参数；负阻尼钳零；超上限钳回；双阈值到位；
 * 运动中判定；步数触顶兜底；非法规则 / 非法相位；留痕四态；时间戳与末帧保留；
 * 同输入确定性。
 */
class SettleTest {

    @Test
    fun `underdamped ratio below critical`() {
        val spec = SettleDamping(stiffness = 1.0, damping = 1.0, mass = 1.0)
        assertTrue(spec.valid)
        assertEquals(0.5, spec.dampingRatio, 1e-9)
        assertEquals(SettleDamping.State.UNDERDAMPED, spec.state)
    }

    @Test
    fun `critical ratio at one`() {
        val spec = SettleDamping(stiffness = 1.0, damping = 2.0, mass = 1.0)
        assertEquals(1.0, spec.dampingRatio, 1e-9)
        assertEquals(SettleDamping.State.CRITICAL, spec.state)
    }

    @Test
    fun `overdamped ratio above one`() {
        val spec = SettleDamping(stiffness = 1.0, damping = 4.0, mass = 1.0)
        assertEquals(2.0, spec.dampingRatio, 1e-9)
        assertEquals(SettleDamping.State.OVERDAMPED, spec.state)
    }

    @Test
    fun `invalid stiffness yields invalid state and nan ratio`() {
        val spec = SettleDamping(stiffness = -1.0, damping = 1.0, mass = 1.0)
        assertFalse(spec.valid)
        assertEquals(SettleDamping.State.INVALID, spec.state)
        assertTrue(spec.dampingRatio.isNaN())
    }

    @Test
    fun `negative damping clamps ratio to zero`() {
        val spec = SettleDamping(stiffness = 1.0, damping = -3.0, mass = 1.0)
        assertEquals(0.0, spec.dampingRatio, 1e-9)
        assertEquals(SettleDamping.State.UNDERDAMPED, spec.state)
    }

    @Test
    fun `huge damping ratio clamps to max`() {
        val spec = SettleDamping(stiffness = 1.0, damping = 1000.0, mass = 1.0)
        assertTrue(spec.dampingRatio <= SettleDamping.MAX_RATIO)
        assertEquals(SettleDamping.State.OVERDAMPED, spec.state)
    }

    @Test
    fun `rest verdict when both thresholds inside`() {
        val rule = ArrivalRule.DEFAULT
        val verdict = rule.verdict(SettlePhase(x = 0.005, v = 0.02), steps = 10)
        assertEquals(ArrivalRule.Verdict.RESTED, verdict)
    }

    @Test
    fun `active verdict when velocity high`() {
        val rule = ArrivalRule.DEFAULT
        val verdict = rule.verdict(SettlePhase(x = 0.005, v = 2.0), steps = 10)
        assertEquals(ArrivalRule.Verdict.ACTIVE, verdict)
    }

    @Test
    fun `capped verdict after max steps fallback`() {
        val rule = ArrivalRule(dispTol = 0.01, velTol = 0.01, maxSteps = 30)
        val verdict = rule.verdict(SettlePhase(x = 0.5, v = 0.6), steps = 30)
        assertEquals(ArrivalRule.Verdict.CAPPED, verdict)
    }

    @Test
    fun `invalid rule yields invalid verdict`() {
        val rule = ArrivalRule(dispTol = 0.0, velTol = 0.01, maxSteps = 30)
        assertFalse(rule.valid)
        assertEquals(ArrivalRule.Verdict.INVALID, rule.verdict(SettlePhase(0.0, 0.0), 1))
    }

    @Test
    fun `non finite phase yields invalid verdict`() {
        val rule = ArrivalRule.DEFAULT
        val verdict = rule.verdict(SettlePhase(Double.NaN, 0.0), steps = 5)
        assertEquals(ArrivalRule.Verdict.INVALID, verdict)
    }

    @Test
    fun `rested trace marks arrived without cap`() {
        val trace = SettleTrace.record(
            ArrivalRule.Verdict.RESTED, SettlePhase(0.004, 0.01), 12, nowMs = 1700000000000L,
        )
        assertTrue(trace.arrived)
        assertFalse(trace.capped)
        assertEquals(12, trace.steps)
        assertEquals(1700000000000L, trace.atMs)
    }

    @Test
    fun `capped trace treats as arrived and leaves cap mark`() {
        val trace = SettleTrace.record(
            ArrivalRule.Verdict.CAPPED, SettlePhase(0.4, 0.3), 120, nowMs = 1700000000999L,
        )
        assertTrue(trace.arrived)
        assertTrue(trace.capped)
        assertEquals(120, trace.steps)
        assertEquals(0.4, trace.lastX, 1e-12)
        assertEquals(0.3, trace.lastV, 1e-12)
    }

    @Test
    fun `active and invalid traces do not count as arrived`() {
        val active = SettleTrace.record(
            ArrivalRule.Verdict.ACTIVE, SettlePhase(0.8, 0.5), 7, nowMs = 1L,
        )
        assertFalse(active.arrived)
        assertFalse(active.capped)
        val invalid = SettleTrace.record(
            ArrivalRule.Verdict.INVALID, SettlePhase(Double.NaN, 0.0), 9, nowMs = 2L,
        )
        assertFalse(invalid.arrived)
        assertEquals(0, invalid.steps)
    }

    @Test
    fun `trace is deterministic for same input`() {
        val phase = SettlePhase(0.2, 0.1)
        val a = SettleTrace.record(ArrivalRule.Verdict.CAPPED, phase, 40, nowMs = 42L)
        val b = SettleTrace.record(ArrivalRule.Verdict.CAPPED, phase, 40, nowMs = 42L)
        assertEquals(a, b)
    }
}
