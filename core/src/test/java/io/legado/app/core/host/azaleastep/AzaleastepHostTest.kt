package io.legado.app.core.host.azaleastep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 杜鹃纹花期分期纯 JVM 单测：正常五期 / 边界（0、1、等分等值点）/ 非法（NaN、负、超 1）/
 * 幂等 / 空态 / 等值归属六类齐，断言均为具体值。
 */
class AzaleastepHostTest {

    private fun host() = AzaleastepHost()

    private fun analyze(h: AzaleastepHost, progress: Double, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Analyze(progress = progress, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(StepReason.READY, h.state.reason)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `zero progress falls into bud`() {
        val h = host()
        analyze(h, 0.0)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.phaseIndex)
        assertEquals(FlowerPhase.BUD, h.state.phase)
        assertEquals(0.0, h.state.lowerBound, 1e-9)
        assertEquals(0.2, h.state.upperBound, 1e-9)
        assertEquals("azalea.phase.bud", h.state.messageKey)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `progress just under first boundary stays bud`() {
        val h = host()
        analyze(h, 0.19)
        assertEquals(FlowerPhase.BUD, h.state.phase)
        assertEquals(0, h.state.phaseIndex)
    }

    @Test
    fun `boundary zero point two equals later phase early`() {
        val h = host()
        analyze(h, 0.2)
        assertEquals(FlowerPhase.EARLY, h.state.phase)
        assertEquals(1, h.state.phaseIndex)
        assertEquals(0.2, h.state.lowerBound, 1e-9)
        assertEquals(0.4, h.state.upperBound, 1e-9)
        assertEquals("equal_to_later", h.state.boundaryRule)
    }

    @Test
    fun `progress just under zero point four stays early`() {
        val h = host()
        analyze(h, 0.39)
        assertEquals(FlowerPhase.EARLY, h.state.phase)
        assertEquals(1, h.state.phaseIndex)
    }

    @Test
    fun `boundary zero point four equals later phase half`() {
        val h = host()
        analyze(h, 0.4)
        assertEquals(FlowerPhase.HALF, h.state.phase)
        assertEquals(2, h.state.phaseIndex)
        assertEquals(0.4, h.state.lowerBound, 1e-9)
        assertEquals(0.6, h.state.upperBound, 1e-9)
    }

    @Test
    fun `middle half falls half`() {
        val h = host()
        analyze(h, 0.5)
        assertEquals(FlowerPhase.HALF, h.state.phase)
        assertEquals(2, h.state.phaseIndex)
    }

    @Test
    fun `boundary zero point six equals later phase full`() {
        val h = host()
        analyze(h, 0.6)
        assertEquals(FlowerPhase.FULL, h.state.phase)
        assertEquals(3, h.state.phaseIndex)
        assertEquals(0.6, h.state.lowerBound, 1e-9)
        assertEquals(0.8, h.state.upperBound, 1e-9)
    }

    @Test
    fun `progress just under zero point eight stays full`() {
        val h = host()
        analyze(h, 0.79)
        assertEquals(FlowerPhase.FULL, h.state.phase)
        assertEquals(3, h.state.phaseIndex)
    }

    @Test
    fun `boundary zero point eight equals later phase wilt`() {
        val h = host()
        analyze(h, 0.8)
        assertEquals(FlowerPhase.WILT, h.state.phase)
        assertEquals(4, h.state.phaseIndex)
        assertEquals(0.8, h.state.lowerBound, 1e-9)
        assertEquals(1.0, h.state.upperBound, 1e-9)
    }

    @Test
    fun `one point zero falls wilt`() {
        val h = host()
        analyze(h, 1.0)
        assertEquals(FlowerPhase.WILT, h.state.phase)
        assertEquals(4, h.state.phaseIndex)
        assertTrue(h.state.resolved)
    }

    @Test
    fun `nan progress fails`() {
        val h = host()
        analyze(h, Double.NaN)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.PROGRESS_NAN, h.state.reason)
        assertEquals(StepMark.PROGRESS_NAN, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(1, h.state.errorCode)
        assertEquals(1, h.stats.nanCount)
    }

    @Test
    fun `negative progress fails below`() {
        val h = host()
        analyze(h, -0.001)
        assertEquals(StepReason.PROGRESS_BELOW, h.state.reason)
        assertEquals(StepMark.PROGRESS_BELOW, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(2, h.state.errorCode)
    }

    @Test
    fun `progress over one fails above`() {
        val h = host()
        analyze(h, 1.001)
        assertEquals(StepReason.PROGRESS_ABOVE, h.state.reason)
        assertEquals(StepMark.PROGRESS_ABOVE, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(3, h.state.errorCode)
    }

    @Test
    fun `idempotent repeated analyze keeps same phase`() {
        val h = host()
        analyze(h, 0.5)
        val first = h.state
        analyze(h, 0.5)
        assertEquals(first.phaseIndex, h.state.phaseIndex)
        assertEquals(first.phase, h.state.phase)
        assertEquals(2, h.stats.readyCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        analyze(h, 0.5)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `phase counts accumulate`() {
        val h = host()
        analyze(h, 0.1)
        analyze(h, 0.3)
        analyze(h, 0.5)
        analyze(h, 0.7)
        analyze(h, 0.9)
        assertEquals(1, h.stats.budCount)
        assertEquals(1, h.stats.earlyCount)
        assertEquals(1, h.stats.halfCount)
        assertEquals(1, h.stats.fullCount)
        assertEquals(1, h.stats.wiltCount)
        assertEquals(5, h.stats.readyCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        analyze(h, 0.5)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["nanCount"])
        assertEquals(1, snap["halfCount"])
    }
}
