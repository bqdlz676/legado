package io.legado.app.core.host.ribbontail

import io.legado.app.core.host.ribbontail.RibbontailEvent
import io.legado.app.core.host.ribbontail.RibbontailHost
import io.legado.app.core.host.ribbontail.RibbontailStage
import io.legado.app.core.host.ribbontail.RibbontailStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 丝带尾摆几何单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbontailHostTest {

    @Test
    fun `fresh host starts empty with zero snapshot`() {
        val h = RibbontailHost()
        assertEquals(RibbontailStage.Empty, h.stage)
        assertEquals(0, h.state.length)
        assertEquals(0, h.state.endOffsetX)
        assertEquals(0, h.state.endOffsetY)
        assertEquals(0, h.state.foldCount)
        assertEquals(0, h.state.maxOffset)
    }

    @Test
    fun `phase ninety points tail straight down`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 90, nowMs = 1000L))
        assertEquals(RibbontailStage.Ready, h.stage)
        assertEquals(0, h.state.endOffsetX)
        assertEquals(160, h.state.endOffsetY)
        assertEquals(160, h.state.maxOffset)
    }

    @Test
    fun `phase zero points tail horizontally right`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 0, nowMs = 1000L))
        assertEquals(160, h.state.endOffsetX)
        assertEquals(0, h.state.endOffsetY)
        assertEquals(5, h.state.foldCount)
    }

    @Test
    fun `phase one eighty points tail horizontally left`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 180, nowMs = 1000L))
        assertEquals(-160, h.state.endOffsetX)
        assertEquals(0, h.state.endOffsetY)
    }

    @Test
    fun `phase two seventy points tail straight up`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 270, nowMs = 1000L))
        assertEquals(0, h.state.endOffsetX)
        assertEquals(-160, h.state.endOffsetY)
    }

    @Test
    fun `phase forty five splits offset equally`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 45, nowMs = 1000L))
        assertEquals(109, h.state.endOffsetX)
        assertEquals(109, h.state.endOffsetY)
    }

    @Test
    fun `fold count bends once when swing amplitude crosses mid table`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 90, nowMs = 1000L))
        assertEquals(6, h.state.foldCount)
    }

    @Test
    fun `fold count is capped at twelve for very long ribbon`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 1000, phaseDeg = 0, nowMs = 1000L))
        assertEquals(12, h.state.foldCount)
    }

    @Test
    fun `zero length ribbon yields empty all zero snapshot`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 0, phaseDeg = 90, nowMs = 1000L))
        assertEquals(RibbontailStage.Empty, h.stage)
        assertEquals(0, h.state.endOffsetX)
        assertEquals(0, h.state.endOffsetY)
        assertEquals(0, h.state.foldCount)
        assertEquals(0, h.state.maxOffset)
    }

    @Test
    fun `short ribbon degrades but still computes offset`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 4, phaseDeg = 0, nowMs = 1000L))
        assertEquals(RibbontailStage.Degraded, h.stage)
        assertEquals(4, h.state.endOffsetX)
        assertEquals(0, h.state.endOffsetY)
    }

    @Test
    fun `negative phase normalizes and degrades`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = -10, nowMs = 1000L))
        assertEquals(RibbontailStage.Degraded, h.stage)
        assertEquals(350, h.state.phaseDeg)
        assertEquals(-26, h.state.endOffsetY)
        assertEquals(152, h.state.endOffsetX)
    }

    @Test
    fun `phase above three sixty normalizes and degrades`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 370, nowMs = 1000L))
        assertEquals(RibbontailStage.Degraded, h.stage)
        assertEquals(10, h.state.phaseDeg)
        assertEquals(26, h.state.endOffsetY)
    }

    @Test
    fun `phase three sixty is legal boundary and stays ready`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 360, nowMs = 1000L))
        assertEquals(RibbontailStage.Ready, h.stage)
        assertEquals(0, h.state.phaseDeg)
        assertEquals(160, h.state.endOffsetX)
    }

    @Test
    fun `negative length enters failed and later events are rejected`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = -1, phaseDeg = 90, nowMs = 1000L))
        assertEquals(RibbontailStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 90, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `repeated identical assessment is idempotent`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 90, nowMs = 1000L))
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 90, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.assessedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 90, nowMs = 1000L))
        h.dispatch(RibbontailEvent.Reset)
        assertEquals(RibbontailStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 160, phaseDeg = 90, nowMs = 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["assessedCount"])
        assertEquals(1L, snap["successCount"])
        assertEquals(1000L, snap["lastStamp"])
        val emptySnap = RibbontailStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }

    @Test
    fun `max offset equals ribbon length on ready snapshot`() {
        val h = RibbontailHost()
        h.dispatch(RibbontailEvent.Assess(length = 96, phaseDeg = 200, nowMs = 1000L))
        assertEquals(RibbontailStage.Ready, h.stage)
        assertEquals(96, h.state.maxOffset)
    }
}
