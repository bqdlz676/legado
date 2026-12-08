package io.legado.app.core.host.embossink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 上墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EmbossinkHostTest {

    private fun host() = EmbossinkHost()

    @Test
    fun `initial state is empty with initial copy key`() {
        val h = host()
        assertEquals(EmbossinkStage.Empty, h.stage)
        assertEquals(InkReason.INITIAL, h.state.reason)
        assertEquals(InkSpec.KEY_INITIAL, h.state.copyKey)
        assertEquals(0, h.state.coverageX1000)
    }

    @Test
    fun `normal ink and relief become ready with coverage computed`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(600, 120, 1000L))
        assertEquals(EmbossinkStage.Ready, h.stage)
        assertEquals(InkReason.READY, h.state.reason)
        assertEquals(624, h.state.coverageX1000)
        assertFalse(h.state.overflow)
        assertFalse(h.state.lowInk)
        assertEquals(600, h.state.suggestedInk)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `coverage above threshold is overflow and ink capped`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(900, 0, 1000L))
        assertEquals(EmbossinkStage.Degraded, h.stage)
        assertEquals(InkReason.OVERFLOW, h.state.reason)
        assertTrue(h.state.overflow)
        assertEquals(900, h.state.coverageX1000)
        assertEquals(820, h.state.suggestedInk)
        assertEquals(1, h.stats.overflowCount)
    }

    @Test
    fun `coverage below threshold is low ink and ink bumped`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(100, 0, 1000L))
        assertEquals(EmbossinkStage.Degraded, h.stage)
        assertEquals(InkReason.LOW_INK, h.state.reason)
        assertTrue(h.state.lowInk)
        assertEquals(100, h.state.coverageX1000)
        assertEquals(250, h.state.suggestedInk)
        assertEquals(1, h.stats.lowCount)
    }

    @Test
    fun `zero ink level is empty ink`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(0, 120, 1000L))
        assertEquals(EmbossinkStage.Empty, h.stage)
        assertEquals(InkReason.EMPTY_INK, h.state.reason)
        assertEquals(InkSpec.KEY_EMPTY_INK, h.state.copyKey)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative ink level fails and is rejected`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(-1, 0, 1000L))
        assertEquals(EmbossinkStage.Failed, h.stage)
        assertEquals(InkReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative relief fails and is rejected`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(500, -1, 1000L))
        assertEquals(EmbossinkStage.Failed, h.stage)
        assertEquals(InkReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative now ms fails and is rejected`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(500, 0, -1L))
        assertEquals(EmbossinkStage.Failed, h.stage)
        assertEquals(InkReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `ink above max is ink out and falls back`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(1200, 0, 1000L))
        assertEquals(EmbossinkStage.Degraded, h.stage)
        assertEquals(InkReason.INK_OUT, h.state.reason)
        assertEquals(1000, h.state.inkLevel)
        assertEquals(1, h.stats.inkOutCount)
        assertTrue(h.stats.fallbackCount >= 1)
    }

    @Test
    fun `relief above max is relief out and falls back`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(500, 400, 1000L))
        assertEquals(EmbossinkStage.Degraded, h.stage)
        assertEquals(InkReason.RELIEF_OUT, h.state.reason)
        assertEquals(300, h.state.reliefHeightX10)
        assertEquals(550, h.state.coverageX1000)
        assertEquals(1, h.stats.reliefOutCount)
    }

    @Test
    fun `coverage exactly at overflow threshold is not overflow`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(860, 0, 1000L))
        assertFalse(h.state.overflow)
        assertEquals(EmbossinkStage.Ready, h.stage)
        assertEquals(860, h.state.coverageX1000)
    }

    @Test
    fun `high coverage is clamped to maximum`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(1000, 300, 1000L))
        assertEquals(1000, h.state.coverageX1000)
        assertTrue(h.state.overflow)
        assertEquals(820, h.state.suggestedInk)
    }

    @Test
    fun `now ms from event is echoed back into snapshot`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(600, 120, 909090L))
        assertEquals(909090L, h.state.nowMs)
    }

    @Test
    fun `reset restores empty initial state but keeps stats`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(900, 0, 1000L))
        h.dispatch(InkEvent.Reset)
        assertEquals(EmbossinkStage.Empty, h.stage)
        assertEquals(InkReason.INITIAL, h.state.reason)
        assertTrue(h.stats.eventTotal >= 2)
        assertTrue(h.stats.overflowCount >= 1)
    }

    @Test
    fun `second ready evaluation increments ready count again`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(600, 120, 1000L))
        h.dispatch(InkEvent.Evaluate(500, 90, 1001L))
        assertEquals(2, h.stats.readyCount)
        assertEquals(EmbossinkStage.Ready, h.stage)
    }

    // 对账 · 复位只清上墨面孔，事件总数与溢墨计数保留具体值。
    @Test
    fun `reset keeps exact accumulated counts`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(900, 0, 1000L))
        h.dispatch(InkEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.overflowCount)
    }

    // 对账 · 快照键回查事件总数与正常计数。
    @Test
    fun `snapshot carries event and ready counters`() {
        val h = host()
        h.dispatch(InkEvent.Evaluate(600, 120, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
    }
}
