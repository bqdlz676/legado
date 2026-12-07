package io.legado.app.core.host.ruyiloop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 如意云头排头纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RuyiloopHostTest {

    private fun host() = RuyiloopHost()

    private fun inspect(h: RuyiloopHost, headCount: Int, edgeWidth: Int, nowMs: Long = 0L) {
        h.dispatch(LoopEvent.Inspect(headCount = headCount, edgeWidth = edgeWidth, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(LoopReason.READY, h.state.reason)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `ready layout splits slot into head and gap`() {
        val h = host()
        inspect(h, 6, 120)
        assertTrue(h.state.resolved)
        assertEquals(20, h.state.slot)
        assertEquals(12, h.state.headWidth)
        assertEquals(8, h.state.gap)
        assertFalse(h.state.needReduce)
        assertEquals(LoopReason.READY, h.state.reason)
        assertEquals("ruyiloop-ready", h.state.messageKey)
        assertEquals("ruyiloop-advice-none", h.state.adviceKey)
        assertEquals(LoopMark.READY, h.lastMark)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `wider edge gives wider head and gap`() {
        val h = host()
        inspect(h, 4, 100)
        assertEquals(25, h.state.slot)
        assertEquals(15, h.state.headWidth)
        assertEquals(10, h.state.gap)
        assertFalse(h.state.needReduce)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `gap equal to minimum stays ready`() {
        val h = host()
        inspect(h, 6, 60)
        assertEquals(10, h.state.slot)
        assertEquals(6, h.state.headWidth)
        assertEquals(4, h.state.gap)
        assertFalse(h.state.needReduce)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `crowded gap below minimum degrades and asks to reduce head`() {
        val h = host()
        inspect(h, 6, 42)
        assertFalse(h.state.resolved)
        assertEquals(7, h.state.slot)
        assertEquals(4, h.state.headWidth)
        assertEquals(3, h.state.gap)
        assertTrue(h.state.needReduce)
        assertEquals(LoopReason.CROWDED, h.state.reason)
        assertEquals("ruyiloop-crowded", h.state.messageKey)
        assertEquals("ruyiloop-advice-reduce-head", h.state.adviceKey)
        assertEquals(LoopMark.CROWDED, h.lastMark)
        assertEquals(LoopStage.Degraded, h.stage)
    }

    @Test
    fun `gap at minimum on eight slot stays ready`() {
        val h = host()
        inspect(h, 6, 48)
        assertEquals(8, h.state.slot)
        assertEquals(4, h.state.headWidth)
        assertEquals(4, h.state.gap)
        assertFalse(h.state.needReduce)
        assertEquals(LoopStage.Ready, h.stage)
    }

    @Test
    fun `zero head count reports empty key`() {
        val h = host()
        inspect(h, 0, 120)
        assertFalse(h.state.resolved)
        assertEquals(LoopReason.COUNT_ZERO, h.state.reason)
        assertEquals("ruyiloop-count-zero", h.state.messageKey)
        assertEquals("ruyiloop-advice-add-head", h.state.adviceKey)
        assertEquals(0, h.state.slot)
        assertEquals(0, h.state.headWidth)
        assertEquals(0, h.state.gap)
        assertEquals(LoopMark.COUNT_ZERO, h.lastMark)
        assertEquals(LoopStage.Empty, h.stage)
    }

    @Test
    fun `zero edge width reports empty key`() {
        val h = host()
        inspect(h, 6, 0)
        assertEquals(LoopReason.WIDTH_ZERO, h.state.reason)
        assertEquals("ruyiloop-width-zero", h.state.messageKey)
        assertEquals("ruyiloop-advice-set-width", h.state.adviceKey)
        assertEquals(LoopMark.WIDTH_ZERO, h.lastMark)
        assertEquals(LoopStage.Empty, h.stage)
    }

    @Test
    fun `negative head count fails with invalid code`() {
        val h = host()
        inspect(h, -1, 120)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals("ruyiloop-invalid-input", h.lastHint)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative edge width fails`() {
        val h = host()
        inspect(h, 6, -1)
        assertEquals(LoopStage.Failed, h.stage)
        assertEquals(LoopMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `validation beats width zero when head count also zero`() {
        val h = host()
        inspect(h, 0, 0)
        assertEquals(LoopReason.COUNT_ZERO, h.state.reason)
        assertEquals(LoopStage.Empty, h.stage)
    }

    @Test
    fun `reset clears resolution and restores empty`() {
        val h = host()
        inspect(h, 6, 120)
        h.dispatch(LoopEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(LoopStage.Empty, h.stage)
        assertEquals(LoopMark.READY, h.lastMark)
    }

    @Test
    fun `stats snapshot on ready carries only event total and ready`() {
        val h = host()
        inspect(h, 6, 120)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["degradedCount"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["crowdCount"])
    }

    @Test
    fun `degraded and empty counters accumulate across inspects`() {
        val h = host()
        inspect(h, 6, 42)
        inspect(h, 6, 0)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.crowdCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(0, h.stats.readyCount)
    }

    @Test
    fun `failed inspect keeps previous valid resolution`() {
        val h = host()
        inspect(h, 6, 120)
        inspect(h, -3, 1)
        assertTrue(h.state.resolved)
        assertEquals(120, h.state.edgeWidth)
        assertEquals(LoopStage.Failed, h.stage)
    }

    @Test
    fun `event total counts every dispatched event including reset`() {
        val h = host()
        inspect(h, 6, 120)
        inspect(h, 6, 0)
        h.dispatch(LoopEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `ready resolution echoes inputs with integer quotient`() {
        val h = host()
        inspect(h, 6, 70)
        assertEquals(6, h.state.headCount)
        assertEquals(70, h.state.edgeWidth)
        assertEquals(11, h.state.slot)
        assertEquals(6, h.state.headWidth)
        assertEquals(5, h.state.gap)
        assertFalse(h.state.needReduce)
    }
}
