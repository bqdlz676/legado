package io.legado.app.core.host.hairtipstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 齐毫分阶纯 JVM 单测：逐条对照派单判据，边界归属断言具体阶序——改坏归属即变红。
 */
class HairtipstepHostTest {

    private fun host() = HairtipstepHost()

    private fun inspect(h: HairtipstepHost, tip: Double, nowMs: Long = 0L) {
        h.dispatch(StepEvent.Inspect(tipLength = tip, nowMs = nowMs))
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
    fun `short tip selects first tier`() {
        val h = host()
        inspect(h, 10.0)
        assertTrue(h.state.resolved)
        assertEquals(StepTier.SELECT, h.state.tier)
        assertEquals(1, h.state.tierIndex)
        assertEquals(0.0, h.state.lowerBound, 0.0)
        assertEquals(15.0, h.state.upperBound, 0.0)
        assertEquals(StepStage.Ready, h.stage)
    }

    @Test
    fun `boundary fifteen belongs to comb tier`() {
        val h = host()
        inspect(h, 15.0)
        assertEquals(StepTier.COMB, h.state.tier)
        assertEquals(2, h.state.tierIndex)
        assertEquals(15.0, h.state.lowerBound, 0.0)
        assertEquals(30.0, h.state.upperBound, 0.0)
    }

    @Test
    fun `mid comb tier`() {
        val h = host()
        inspect(h, 20.0)
        assertEquals(StepTier.COMB, h.state.tier)
        assertEquals(2, h.state.tierIndex)
    }

    @Test
    fun `boundary thirty belongs to align tier`() {
        val h = host()
        inspect(h, 30.0)
        assertEquals(StepTier.ALIGN, h.state.tier)
        assertEquals(3, h.state.tierIndex)
        assertEquals(30.0, h.state.lowerBound, 0.0)
        assertEquals(45.0, h.state.upperBound, 0.0)
    }

    @Test
    fun `boundary forty five belongs to tie tier`() {
        val h = host()
        inspect(h, 45.0)
        assertEquals(StepTier.TIE, h.state.tier)
        assertEquals(4, h.state.tierIndex)
        assertEquals(45.0, h.state.lowerBound, 0.0)
        assertEquals(60.0, h.state.upperBound, 0.0)
    }

    @Test
    fun `boundary sixty belongs to mount tier`() {
        val h = host()
        inspect(h, 60.0)
        assertEquals(StepTier.MOUNT, h.state.tier)
        assertEquals(5, h.state.tierIndex)
        assertEquals(60.0, h.state.lowerBound, 0.0)
        assertEquals(120.0, h.state.upperBound, 0.0)
    }

    @Test
    fun `long mount tier`() {
        val h = host()
        inspect(h, 90.0)
        assertEquals(StepTier.MOUNT, h.state.tier)
        assertEquals(5, h.state.tierIndex)
        assertTrue(h.state.resolved)
    }

    @Test
    fun `tip zero reports empty`() {
        val h = host()
        inspect(h, 0.0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.TIP_ZERO, h.state.reason)
        assertEquals("hairtipstep-tip-zero", h.state.messageKey)
        assertEquals("hairtipstep-advice-set-tip", h.state.adviceKey)
        assertEquals(1, h.state.reasonCode)
        assertEquals(0, h.state.tierIndex)
        assertEquals(StepMark.TIP_ZERO, h.lastMark)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative tip fails`() {
        val h = host()
        inspect(h, -3.0)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(3, h.state.reasonCode)
        assertEquals("hairtipstep-invalid-negative", h.lastHint)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `nan tip fails deterministically`() {
        val h = host()
        inspect(h, Double.NaN)
        assertEquals(StepMark.INVALID, h.lastMark)
        assertEquals(StepStage.Failed, h.stage)
        assertEquals(4, h.state.reasonCode)
    }

    @Test
    fun `oversize tip degrades`() {
        val h = host()
        inspect(h, 130.0)
        assertFalse(h.state.resolved)
        assertEquals(StepReason.TOO_LONG, h.state.reason)
        assertEquals(StepMark.TOO_LONG, h.lastMark)
        assertEquals(StepStage.Degraded, h.stage)
        assertEquals(5, h.state.reasonCode)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 20.0)
        h.dispatch(StepEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(StepStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `tier counts accumulate separately`() {
        val h = host()
        inspect(h, 10.0)
        inspect(h, 20.0)
        inspect(h, 20.0)
        assertEquals(1, h.stats.selectCount)
        assertEquals(2, h.stats.combCount)
        assertEquals(3, h.stats.readyCount)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 20.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["combCount"])
        assertEquals(0, snap["selectCount"])
        assertEquals(0, snap["alignCount"])
        assertEquals(0, snap["tieCount"])
        assertEquals(0, snap["mountCount"])
    }

    // 边界 · 达到超长上限 120 仍属末阶，不判超长。
    @Test
    fun `upper max tip stays mount ready`() {
        val h = host()
        inspect(h, 120.0)
        assertEquals(StepTier.MOUNT, h.state.tier)
        assertTrue(h.state.resolved)
        assertEquals(0, h.state.reasonCode)
        assertEquals(StepStage.Ready, h.stage)
    }

    // 对账 · 非法事件累计失败计数，事件总数守恒。
    @Test
    fun `invalid events accumulate failed count`() {
        val h = host()
        inspect(h, -3.0)
        inspect(h, Double.NaN)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.failedCount)
        assertEquals(0, h.stats.readyCount)
    }
}
