package io.legado.app.core.host.ribbonblank

import io.legado.app.core.host.ribbonblank.BlankKind
import io.legado.app.core.host.ribbonblank.RibbonblankEvent
import io.legado.app.core.host.ribbonblank.RibbonblankHost
import io.legado.app.core.host.ribbonblank.RibbonblankStage
import io.legado.app.core.host.ribbonblank.RibbonblankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签空态状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RibbonblankHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = RibbonblankHost()
        assertEquals(RibbonblankStage.Empty, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
    }

    @Test
    fun `healthy bookmarks yield ready state with blank keys`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 3, valid = true, pageH = 800, nowMs = 1000L))
        assertEquals(RibbonblankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(0, h.state.reasonCode)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
    }

    @Test
    fun `no bookmarks maps to empty copy key and reason code one`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 0, valid = true, pageH = 800, nowMs = 1000L))
        assertEquals(RibbonblankStage.Empty, h.stage)
        assertEquals(BlankKind.NoBookmark, h.state.kind)
        assertEquals("ribbon.blank.none", h.state.copyKey)
        assertEquals("ribbon.blank.none.tip", h.state.suggestion)
        assertEquals(1, h.state.reasonCode)
    }

    @Test
    fun `invalid bookmark maps to degraded copy key and reason code two`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 2, valid = false, pageH = 800, nowMs = 1000L))
        assertEquals(RibbonblankStage.Degraded, h.stage)
        assertEquals(BlankKind.InvalidBookmark, h.state.kind)
        assertEquals("ribbon.blank.invalid", h.state.copyKey)
        assertEquals("ribbon.blank.invalid.tip", h.state.suggestion)
        assertEquals(2, h.state.reasonCode)
    }

    @Test
    fun `zero page height maps to degraded zero copy key and reason code three`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 2, valid = true, pageH = 0, nowMs = 1000L))
        assertEquals(RibbonblankStage.Degraded, h.stage)
        assertEquals(BlankKind.ZeroPage, h.state.kind)
        assertEquals("ribbon.blank.zero", h.state.copyKey)
        assertEquals("ribbon.blank.zero.tip", h.state.suggestion)
        assertEquals(3, h.state.reasonCode)
    }

    @Test
    fun `zero page priority beats missing bookmarks`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 0, valid = true, pageH = 0, nowMs = 1000L))
        assertEquals(BlankKind.ZeroPage, h.state.kind)
        assertEquals(3, h.state.reasonCode)
    }

    @Test
    fun `zero page priority beats invalid bookmark`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 2, valid = false, pageH = 0, nowMs = 1000L))
        assertEquals(BlankKind.ZeroPage, h.state.kind)
        assertEquals(3, h.state.reasonCode)
    }

    @Test
    fun `missing bookmark beats invalid flag when count is zero`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 0, valid = false, pageH = 800, nowMs = 1000L))
        assertEquals(BlankKind.NoBookmark, h.state.kind)
        assertEquals(1, h.state.reasonCode)
    }

    @Test
    fun `repeated identical assessment is idempotent`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 0, valid = true, pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 0, valid = true, pageH = 800, nowMs = 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1, h.stats.assessedCount)
    }

    @Test
    fun `negative bookmark count enters failed and later events are rejected`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = -1, valid = true, pageH = 800, nowMs = 1000L))
        assertEquals(RibbonblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 1, valid = true, pageH = 800, nowMs = 1001L))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 0, valid = true, pageH = 800, nowMs = 1000L))
        h.dispatch(RibbonblankEvent.Reset)
        assertEquals(RibbonblankStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 2, valid = false, pageH = 800, nowMs = 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1L, snap["eventTotal"])
        assertEquals(1L, snap["assessedCount"])
        assertEquals(1L, snap["invalidCount"])
        assertEquals(1000L, snap["lastStamp"])
        val emptySnap = RibbonblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0L })
    }

    @Test
    fun `positive lower bound accepts ready at count one page height one`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = 1, valid = true, pageH = 1, nowMs = 1000L))
        assertEquals(RibbonblankStage.Ready, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
        assertEquals(0, h.state.reasonCode)
        assertEquals(0, h.stats.invalidCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset after failed clears reason and returns to empty`() {
        val h = RibbonblankHost()
        h.dispatch(RibbonblankEvent.Assess(bookmarkCount = -1, valid = true, pageH = 800, nowMs = 1000L))
        assertEquals(RibbonblankStage.Failed, h.stage)
        h.dispatch(RibbonblankEvent.Reset)
        assertEquals(RibbonblankStage.Empty, h.stage)
        assertEquals("", h.reason)
    }
}
