package io.legado.app.core.host.embossblank2

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 三态空态状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Embossblank2HostTest {

    private fun host() = Embossblank2Host()

    @Test
    fun `initial state is empty with initial copy key`() {
        val h = host()
        assertEquals(Embossblank2Stage.Empty, h.stage)
        assertEquals(Blank2Reason.INITIAL, h.state.reason)
        assertEquals(Blank2Spec.KEY_INITIAL, h.state.copyKey)
        assertEquals(0, h.state.suggestSizePx)
    }

    @Test
    fun `positive parameters become ready and suggestions echo inputs`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(24, 8, 80, 1000L))
        assertEquals(Embossblank2Stage.Ready, h.stage)
        assertEquals(Blank2Reason.READY, h.state.reason)
        assertEquals(24, h.state.suggestSizePx)
        assertEquals(8, h.state.suggestStroke)
        assertEquals(80, h.state.suggestReliefX10)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `zero size is empty size with default suggestions`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(0, 8, 80, 1000L))
        assertEquals(Embossblank2Stage.Empty, h.stage)
        assertEquals(Blank2Reason.EMPTY_SIZE, h.state.reason)
        assertEquals(Blank2Spec.KEY_SIZE_ZERO, h.state.copyKey)
        assertEquals(24, h.state.suggestSizePx)
        assertEquals(8, h.state.suggestStroke)
        assertEquals(80, h.state.suggestReliefX10)
        assertEquals(1, h.stats.sizeZeroCount)
    }

    @Test
    fun `zero stroke is empty stroke with default suggestions`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(24, 0, 80, 1000L))
        assertEquals(Embossblank2Stage.Empty, h.stage)
        assertEquals(Blank2Reason.EMPTY_STROKE, h.state.reason)
        assertEquals(Blank2Spec.KEY_STROKE_ILLEGAL, h.state.copyKey)
        assertEquals(8, h.state.suggestStroke)
        assertEquals(1, h.stats.strokeZeroCount)
    }

    @Test
    fun `zero relief is empty relief with default suggestions`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(24, 8, 0, 1000L))
        assertEquals(Embossblank2Stage.Empty, h.stage)
        assertEquals(Blank2Reason.EMPTY_RELIEF, h.state.reason)
        assertEquals(Blank2Spec.KEY_RELIEF_ZERO, h.state.copyKey)
        assertEquals(80, h.state.suggestReliefX10)
        assertEquals(1, h.stats.reliefZeroCount)
    }

    @Test
    fun `negative size fails and is rejected`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(-1, 8, 80, 1000L))
        assertEquals(Embossblank2Stage.Failed, h.stage)
        assertEquals(Blank2Reason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative stroke fails and is rejected`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(24, -2, 80, 1000L))
        assertEquals(Embossblank2Stage.Failed, h.stage)
        assertEquals(Blank2Reason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative relief fails and is rejected`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(24, 8, -3, 1000L))
        assertEquals(Embossblank2Stage.Failed, h.stage)
        assertEquals(Blank2Reason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative now ms fails and is rejected`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(24, 8, 80, -1L))
        assertEquals(Embossblank2Stage.Failed, h.stage)
        assertEquals(Blank2Reason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `size zero snapshot keeps other inputs`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(0, 6, 90, 1000L))
        assertEquals(6, h.state.strokeWidth)
        assertEquals(90, h.state.reliefHeightX10)
    }

    @Test
    fun `stroke zero snapshot keeps other inputs`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(30, 0, 90, 1000L))
        assertEquals(30, h.state.sizePx)
        assertEquals(90, h.state.reliefHeightX10)
    }

    @Test
    fun `relief zero snapshot keeps other inputs`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(30, 6, 0, 1000L))
        assertEquals(30, h.state.sizePx)
        assertEquals(6, h.state.strokeWidth)
    }

    @Test
    fun `now ms from event is echoed back into snapshot`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(24, 8, 80, 313131L))
        assertEquals(313131L, h.state.nowMs)
    }

    @Test
    fun `reset restores empty initial state but keeps stats`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(0, 8, 80, 1000L))
        h.dispatch(Blank2Event.Reset)
        assertEquals(Embossblank2Stage.Empty, h.stage)
        assertEquals(Blank2Reason.INITIAL, h.state.reason)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.sizeZeroCount)
    }

    @Test
    fun `second ready evaluation increments ready count again`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(24, 8, 80, 1000L))
        h.dispatch(Blank2Event.Evaluate(30, 10, 90, 1001L))
        assertEquals(2, h.stats.readyCount)
        assertEquals(Embossblank2Stage.Ready, h.stage)
    }

    // 对账 · 字号落空态计入兜底数。
    @Test
    fun `size zero counts as one fallback`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(0, 8, 80, 1000L))
        assertEquals(1, h.stats.fallbackCount)
    }

    // 对账 · 快照键回查事件总数与字号零计数。
    @Test
    fun `snapshot carries event and size zero counters`() {
        val h = host()
        h.dispatch(Blank2Event.Evaluate(0, 8, 80, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["sizeZeroCount"])
    }
}
