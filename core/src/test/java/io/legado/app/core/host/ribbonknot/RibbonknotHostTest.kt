package io.legado.app.core.host.ribbonknot

import io.legado.app.core.host.ribbonknot.RibbonknotEvent
import io.legado.app.core.host.ribbonknot.RibbonknotHost
import io.legado.app.core.host.ribbonknot.RibbonknotStage
import io.legado.app.core.host.ribbonknot.RibbonknotStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丝带结扣几何单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbonknotHostTest {

    @Test
    fun `fresh host starts empty with zero snapshot`() {
        val h = RibbonknotHost()
        assertEquals(RibbonknotStage.Empty, h.stage)
        assertEquals(0, h.state.totalLength)
        assertEquals(0, h.state.placeholderW)
        assertEquals(0, h.state.placeholderH)
        assertEquals(0, h.state.leftLength)
        assertEquals(0, h.state.rightLength)
        assertFalse(h.state.shadowNeeded)
    }

    @Test
    fun `centered knot splits ribbon evenly and casts shadow`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = 16, nowMs = 1000L))
        assertEquals(RibbonknotStage.Ready, h.stage)
        assertEquals(16, h.state.placeholderW)
        assertEquals(21, h.state.placeholderH)
        assertEquals(100, h.state.leftLength)
        assertEquals(100, h.state.rightLength)
        assertTrue(h.state.shadowNeeded)
    }

    @Test
    fun `knot at left edge keeps whole ribbon on right`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 0, width = 16, nowMs = 1000L))
        assertEquals(0, h.state.leftLength)
        assertEquals(200, h.state.rightLength)
    }

    @Test
    fun `knot at right edge keeps whole ribbon on left`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 1000, width = 16, nowMs = 1000L))
        assertEquals(200, h.state.leftLength)
        assertEquals(0, h.state.rightLength)
    }

    @Test
    fun `knot at three tenths splits sixty and one forty`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 300, width = 16, nowMs = 1000L))
        assertEquals(60, h.state.leftLength)
        assertEquals(140, h.state.rightLength)
    }

    @Test
    fun `thin ribbon does not cast shadow`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = 8, nowMs = 1000L))
        assertEquals(RibbonknotStage.Degraded, h.stage)
        assertFalse(h.state.shadowNeeded)
    }

    @Test
    fun `knot near left edge does not cast shadow`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 40, width = 16, nowMs = 1000L))
        assertFalse(h.state.shadowNeeded)
    }

    @Test
    fun `knot near right edge does not cast shadow`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 960, width = 16, nowMs = 1000L))
        assertFalse(h.state.shadowNeeded)
    }

    @Test
    fun `zero total length yields empty all zero snapshot`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 0, knotRatio = 500, width = 16, nowMs = 1000L))
        assertEquals(RibbonknotStage.Empty, h.stage)
        assertEquals(0, h.state.placeholderW)
        assertEquals(0, h.state.leftLength)
        assertEquals(0, h.state.rightLength)
        assertFalse(h.state.shadowNeeded)
    }

    @Test
    fun `negative width enters failed`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = -1, nowMs = 1000L))
        assertEquals(RibbonknotStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative total length enters failed`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = -5, knotRatio = 500, width = 16, nowMs = 1000L))
        assertEquals(RibbonknotStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative ratio clamps to zero and degrades`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = -50, width = 16, nowMs = 1000L))
        assertEquals(RibbonknotStage.Degraded, h.stage)
        assertEquals(0, h.state.knotRatio)
        assertEquals(0, h.state.leftLength)
        assertEquals(200, h.state.rightLength)
    }

    @Test
    fun `ratio above thousand clamps to thousand and degrades`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 1200, width = 16, nowMs = 1000L))
        assertEquals(RibbonknotStage.Degraded, h.stage)
        assertEquals(1000, h.state.knotRatio)
        assertEquals(200, h.state.leftLength)
        assertEquals(0, h.state.rightLength)
    }

    @Test
    fun `narrow width degrades placement`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = 4, nowMs = 1000L))
        assertEquals(RibbonknotStage.Degraded, h.stage)
        assertEquals(4, h.state.placeholderW)
        assertEquals(5, h.state.placeholderH)
    }

    @Test
    fun `repeated identical assessment is idempotent`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = 16, nowMs = 1000L))
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = 16, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.assessedCount)
    }

    @Test
    fun `failed host rejects later events`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = -1, knotRatio = 500, width = 16, nowMs = 1000L))
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = 16, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = 16, nowMs = 1000L))
        h.dispatch(RibbonknotEvent.Reset)
        assertEquals(RibbonknotStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = RibbonknotHost()
        h.dispatch(RibbonknotEvent.Assess(totalLength = 200, knotRatio = 500, width = 16, nowMs = 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["assessedCount"])
        assertEquals(1L, snap["successCount"])
        assertEquals(1000L, snap["lastStamp"])
        val emptySnap = RibbonknotStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }
}
