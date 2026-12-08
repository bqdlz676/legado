package io.legado.app.core.host.embossstroke

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笔画压深状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class EmbossstrokeHostTest {

    private fun host() = EmbossstrokeHost()

    @Test
    fun `initial state is empty with initial copy key`() {
        val h = host()
        assertEquals(EmbossstrokeStage.Empty, h.stage)
        assertEquals(StrokeReason.INITIAL, h.state.reason)
        assertEquals(StrokeSpec.KEY_INITIAL, h.state.copyKey)
        assertEquals(0, h.state.reliefHeightX10)
    }

    @Test
    fun `normal stroke and depth become ready with relief computed`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(8, 80, 1000L))
        assertEquals(EmbossstrokeStage.Ready, h.stage)
        assertEquals(StrokeReason.READY, h.state.reason)
        assertEquals(12, h.state.reliefHeightX10)
        assertFalse(h.state.blurred)
        assertEquals(80, h.state.suggestedDepthX10)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `stroke below three is blurred and depth halved`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(2, 80, 1000L))
        assertEquals(EmbossstrokeStage.Degraded, h.stage)
        assertEquals(StrokeReason.BLURRED, h.state.reason)
        assertTrue(h.state.blurred)
        assertEquals(3, h.state.reliefHeightX10)
        assertEquals(40, h.state.suggestedDepthX10)
        assertEquals(1, h.stats.blurCount)
    }

    @Test
    fun `stroke exactly three is not blurred`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(3, 80, 1000L))
        assertFalse(h.state.blurred)
        assertEquals(EmbossstrokeStage.Ready, h.stage)
        assertEquals(4, h.state.reliefHeightX10)
    }

    @Test
    fun `relief above twice stroke width is tall and depth reduced`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(5, 200, 1000L))
        assertEquals(EmbossstrokeStage.Degraded, h.stage)
        assertEquals(StrokeReason.RELIEF_TALL, h.state.reason)
        assertEquals(20, h.state.reliefHeightX10)
        assertEquals(140, h.state.suggestedDepthX10)
        assertEquals(1, h.stats.tallCount)
    }

    @Test
    fun `zero stroke width is empty stroke`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(0, 80, 1000L))
        assertEquals(EmbossstrokeStage.Empty, h.stage)
        assertEquals(StrokeReason.EMPTY_STROKE, h.state.reason)
        assertEquals(StrokeSpec.KEY_EMPTY_STROKE, h.state.copyKey)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative stroke width fails and is rejected`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(-1, 80, 1000L))
        assertEquals(EmbossstrokeStage.Failed, h.stage)
        assertEquals(StrokeReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative depth fails and is rejected`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(8, -5, 1000L))
        assertEquals(EmbossstrokeStage.Failed, h.stage)
        assertEquals(StrokeReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative now ms fails and is rejected`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(8, 80, -1L))
        assertEquals(EmbossstrokeStage.Failed, h.stage)
        assertEquals(StrokeReason.INVALID, h.state.reason)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stroke above max is stroke out and falls back`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(50, 80, 1000L))
        assertEquals(EmbossstrokeStage.Degraded, h.stage)
        assertEquals(StrokeReason.STROKE_OUT, h.state.reason)
        assertEquals(8, h.state.strokeWidth)
        assertEquals(12, h.state.reliefHeightX10)
        assertEquals(1, h.stats.strokeOutCount)
        assertTrue(h.stats.fallbackCount >= 1)
    }

    @Test
    fun `depth above max is depth out and falls back`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(8, 300, 1000L))
        assertEquals(EmbossstrokeStage.Degraded, h.stage)
        assertEquals(StrokeReason.DEPTH_OUT, h.state.reason)
        assertEquals(80, h.state.depthX10)
        assertEquals(12, h.state.reliefHeightX10)
        assertEquals(1, h.stats.depthOutCount)
    }

    @Test
    fun `boundary maximum stroke with moderate depth is ready`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(40, 100, 1000L))
        assertEquals(EmbossstrokeStage.Ready, h.stage)
        assertEquals(StrokeReason.READY, h.state.reason)
        assertEquals(80, h.state.reliefHeightX10)
    }

    @Test
    fun `now ms from event is echoed back into snapshot`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(8, 80, 424242L))
        assertEquals(424242L, h.state.nowMs)
    }

    @Test
    fun `reset restores empty initial state but keeps stats`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(2, 80, 1000L))
        h.dispatch(StrokeEvent.Reset)
        assertEquals(EmbossstrokeStage.Empty, h.stage)
        assertEquals(StrokeReason.INITIAL, h.state.reason)
        assertTrue(h.stats.eventTotal >= 2)
        assertTrue(h.stats.blurCount >= 1)
    }

    @Test
    fun `second ready evaluation increments ready count again`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(8, 80, 1000L))
        h.dispatch(StrokeEvent.Evaluate(10, 80, 1001L))
        assertEquals(2, h.stats.readyCount)
        assertEquals(EmbossstrokeStage.Ready, h.stage)
    }

    // 对账 · 复位只清笔画面孔，事件总数与糊笔计数保留具体值。
    @Test
    fun `reset keeps exact accumulated counts`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(2, 80, 1000L))
        h.dispatch(StrokeEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.blurCount)
    }

    // 对账 · 快照键回查事件总数与正常计数。
    @Test
    fun `snapshot carries event and ready counters`() {
        val h = host()
        h.dispatch(StrokeEvent.Evaluate(8, 80, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
    }
}
