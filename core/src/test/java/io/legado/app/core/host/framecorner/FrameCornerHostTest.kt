package io.legado.app.core.host.framecorner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 角饰占比单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FrameCornerHostTest {

    @Test
    fun `fresh host starts empty with zero corner`() {
        val h = FrameCornerHost()
        assertEquals(FrameCornerStage.Empty, h.stage)
        assertEquals(0, h.state.cornerLen)
        assertEquals(0, h.state.frameW)
        assertEquals(0, h.state.ratioPermille)
        assertFalse(h.state.crowded)
        assertEquals(0, h.state.suggestedLen)
    }

    @Test
    fun `normal corner computes permille ratio`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(20, 200, 1000L))
        assertEquals(FrameCornerStage.Ready, h.stage)
        assertEquals(100, h.state.ratioPermille)
        assertFalse(h.state.crowded)
        assertEquals(50, h.state.suggestedLen)
    }

    @Test
    fun `ratio multiplies length by thousand then divides width`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(50, 200, 1000L))
        assertEquals(250, h.state.ratioPermille)
    }

    @Test
    fun `ratio at threshold two fifty does not crowd`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(50, 200, 1000L))
        assertFalse(h.state.crowded)
        assertEquals(FrameCornerStage.Ready, h.stage)
    }

    @Test
    fun `ratio above threshold marks crowded degraded`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(60, 200, 1000L))
        assertEquals(300, h.state.ratioPermille)
        assertTrue(h.state.crowded)
        assertEquals(FrameCornerStage.Degraded, h.stage)
        assertEquals(FrameCornerMark.CROWDED, h.lastMark)
        assertEquals(1, h.stats.crowdedCount)
    }

    @Test
    fun `suggested length follows threshold share of frame width`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(20, 400, 1000L))
        assertEquals(100, h.state.suggestedLen)
    }

    @Test
    fun `zero frame width enters failed`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(20, 0, 1000L))
        assertEquals(FrameCornerStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
        assertEquals(FrameCornerMark.INVALID, h.lastMark)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative corner length enters failed`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(-1, 200, 1000L))
        assertEquals(FrameCornerStage.Failed, h.stage)
    }

    @Test
    fun `negative frame width enters failed`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(20, -2, 1000L))
        assertEquals(FrameCornerStage.Failed, h.stage)
    }

    @Test
    fun `ratio integer division truncates toward zero`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(1, 7, 1000L))
        assertEquals(142, h.state.ratioPermille)
        assertFalse(h.state.crowded)
    }

    @Test
    fun `repeated same corner is idempotent`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(20, 200, 1000L))
        h.dispatch(FrameCornerEvent.SetCorner(20, 200, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(FrameCornerMark.IDEMPOTENT, h.lastMark)
        assertEquals(100, h.state.ratioPermille)
    }

    @Test
    fun `reset returns empty and suggested length falls back to zero`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(20, 200, 1000L))
        h.dispatch(FrameCornerEvent.Reset)
        assertEquals(FrameCornerStage.Empty, h.stage)
        assertEquals(0, h.state.frameW)
        assertEquals(0, h.state.suggestedLen)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FrameCornerMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(20, 0, 1000L))
        h.dispatch(FrameCornerEvent.SetCorner(20, 200, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FrameCornerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = FrameCornerHost()
        h.dispatch(FrameCornerEvent.SetCorner(60, 200, 1000L))
        h.dispatch(FrameCornerEvent.SetCorner(60, 200, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["crowdedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = FrameCornerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
