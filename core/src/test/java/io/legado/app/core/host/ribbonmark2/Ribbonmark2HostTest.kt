package io.legado.app.core.host.ribbonmark2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 夹绸书签状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Ribbonmark2HostTest {

    @Test
    fun `fresh host starts empty with zero geometry`() {
        val h = Ribbonmark2Host()
        assertEquals(Ribbonmark2Stage.Empty, h.stage)
        assertEquals(0, h.state.exposed)
        assertEquals(0, h.state.suggestedDepth)
        assertFalse(h.state.gripOk)
    }

    @Test
    fun `normal deep insert yields ready state with exposed tail and safe grip`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 40, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        assertEquals(Ribbonmark2Stage.Ready, h.stage)
        assertEquals(80, h.state.exposed)
        assertTrue(h.state.gripOk)
        assertEquals(20, h.state.gripMargin)
        assertEquals(40, h.state.suggestedDepth)
    }

    @Test
    fun `shallow insert reports weak grip and suggests two page thickness`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 10, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        assertFalse(h.state.gripOk)
        assertEquals(-10, h.state.gripMargin)
        assertEquals(20, h.state.suggestedDepth)
        assertEquals(110, h.state.exposed)
    }

    @Test
    fun `depth exactly two page thickness counts as enough grip`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 20, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        assertTrue(h.state.gripOk)
        assertEquals(0, h.state.gripMargin)
    }

    @Test
    fun `negative depth falls back to zero and counts invalid`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = -5, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        assertEquals(0, h.state.spec.depth)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(Ribbonmark2Mark.INVALID, h.lastMark)
        assertEquals(Ribbonmark2Stage.Degraded, h.stage)
        assertFalse(h.state.gripOk)
    }

    @Test
    fun `depth above ribbon length clamps to length and leaves no exposed tail`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 200, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        assertEquals(120, h.state.spec.depth)
        assertEquals(0, h.state.exposed)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Ribbonmark2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `zero thickness enters failed and later events are rejected`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 20, ribbonLen = 120, thickness = 0, nowMs = 1000L))
        assertEquals(Ribbonmark2Stage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(Ribbonmark2Event.Place(depth = 40, ribbonLen = 120, thickness = 10, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Ribbonmark2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative thickness enters failed`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 20, ribbonLen = 120, thickness = -3, nowMs = 1000L))
        assertEquals(Ribbonmark2Stage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero ribbon length enters failed`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 20, ribbonLen = 0, thickness = 10, nowMs = 1000L))
        assertEquals(Ribbonmark2Stage.Failed, h.stage)
        assertTrue(h.reason.contains("总长"))
    }

    @Test
    fun `tune depth after place updates exposed length and grip`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 40, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        h.dispatch(Ribbonmark2Event.TuneDepth(depth = 60, nowMs = 1001L))
        assertEquals(60, h.state.spec.depth)
        assertEquals(60, h.state.exposed)
        assertTrue(h.state.gripOk)
    }

    @Test
    fun `tune before place is rejected and stays empty`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.TuneDepth(depth = 30, nowMs = 1000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Ribbonmark2Mark.REJECTED, h.lastMark)
        assertEquals(Ribbonmark2Stage.Empty, h.stage)
    }

    @Test
    fun `repeated identical place is idempotent`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 40, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        h.dispatch(Ribbonmark2Event.Place(depth = 40, ribbonLen = 120, thickness = 10, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Ribbonmark2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 40, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        h.dispatch(Ribbonmark2Event.Reset)
        assertEquals(Ribbonmark2Stage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(0, h.state.exposed)
    }

    @Test
    fun `suggested depth is capped at ribbon length when grip need exceeds length`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = 0, ribbonLen = 120, thickness = 100, nowMs = 1000L))
        assertFalse(h.state.gripOk)
        assertEquals(120, h.state.suggestedDepth)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = Ribbonmark2Host()
        h.dispatch(Ribbonmark2Event.Place(depth = -5, ribbonLen = 120, thickness = 10, nowMs = 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["invalidCount"])
        assertEquals(1000L, snap["lastStamp"])
        val emptySnap = Ribbonmark2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
