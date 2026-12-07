package io.legado.app.core.host.ribbonsheart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 护书皮状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbonsheartHostTest {

    @Test
    fun `fresh host starts empty with zero wrap figures`() {
        val h = RibbonsheartHost()
        assertEquals(RibbonsheartStage.Empty, h.stage)
        assertEquals(0, h.state.margin)
        assertEquals(0, h.state.seamCount)
        assertFalse(h.state.seamNeeded)
    }

    @Test
    fun `full cover leaves positive spare and needs no seam`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 100, thickness = 30, nowMs = 1000L))
        assertEquals(RibbonsheartStage.Ready, h.stage)
        assertEquals(60, h.state.required)
        assertEquals(40, h.state.margin)
        assertEquals(40, h.state.spare)
        assertFalse(h.state.seamNeeded)
        assertEquals(0, h.state.seamCount)
        assertEquals(100, h.state.suggestedWidth)
    }

    @Test
    fun `width exactly equal to required leaves zero margin and no seam`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 60, thickness = 30, nowMs = 1000L))
        assertEquals(0, h.state.margin)
        assertFalse(h.state.seamNeeded)
        assertEquals(0, h.state.seamCount)
    }

    @Test
    fun `short cover needs one seam when deficit reaches one seam width`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 20, thickness = 30, nowMs = 1000L))
        assertEquals(-40, h.state.margin)
        assertTrue(h.state.seamNeeded)
        assertEquals(1, h.state.seamCount)
        assertEquals(100, h.state.suggestedWidth)
    }

    @Test
    fun `seam count rounds up to second seam`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 19, thickness = 30, nowMs = 1000L))
        assertEquals(-41, h.state.margin)
        assertEquals(2, h.state.seamCount)
    }

    @Test
    fun `negative width falls back to zero and counts invalid`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = -5, thickness = 30, nowMs = 1000L))
        assertEquals(0, h.state.spec.width)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(RibbonsheartMark.INVALID, h.lastMark)
        assertEquals(RibbonsheartStage.Degraded, h.stage)
    }

    @Test
    fun `oversized width clamps to upper bound and counts clamped`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 700, thickness = 30, nowMs = 1000L))
        assertEquals(600, h.state.spec.width)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RibbonsheartMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `zero thickness enters failed and later events are rejected`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 80, thickness = 0, nowMs = 1000L))
        assertEquals(RibbonsheartStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(RibbonsheartEvent.Measure(width = 100, thickness = 30, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonsheartMark.REJECTED, h.lastMark)
    }

    @Test
    fun `negative thickness enters failed`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 80, thickness = -4, nowMs = 1000L))
        assertEquals(RibbonsheartStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `tune width after measure updates margin`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 100, thickness = 30, nowMs = 1000L))
        h.dispatch(RibbonsheartEvent.TuneWidth(width = 80, nowMs = 1001L))
        assertEquals(80, h.state.spec.width)
        assertEquals(20, h.state.margin)
    }

    @Test
    fun `tune before measure is rejected and stays empty`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.TuneWidth(width = 80, nowMs = 1000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RibbonsheartMark.REJECTED, h.lastMark)
        assertEquals(RibbonsheartStage.Empty, h.stage)
    }

    @Test
    fun `repeated identical measure is idempotent`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 100, thickness = 30, nowMs = 1000L))
        h.dispatch(RibbonsheartEvent.Measure(width = 100, thickness = 30, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(RibbonsheartMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 100, thickness = 30, nowMs = 1000L))
        h.dispatch(RibbonsheartEvent.Reset)
        assertEquals(RibbonsheartStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(0, h.state.margin)
    }

    @Test
    fun `suggested width adds one seam width when cover is short`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 20, thickness = 30, nowMs = 1000L))
        assertEquals(60, h.state.required)
        assertEquals(100, h.state.suggestedWidth)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = RibbonsheartHost()
        h.dispatch(RibbonsheartEvent.Measure(width = 100, thickness = 30, nowMs = 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["successCount"])
        assertEquals(1000L, snap["lastStamp"])
        val emptySnap = RibbonsheartStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
