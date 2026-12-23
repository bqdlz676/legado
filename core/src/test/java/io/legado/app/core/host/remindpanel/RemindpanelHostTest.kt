package io.legado.app.core.host.remindpanel

import io.legado.app.core.host.remindpanel.PanelAction
import io.legado.app.core.host.remindpanel.PanelMark
import io.legado.app.core.host.remindpanel.PanelPriority
import io.legado.app.core.host.remindpanel.RemindpanelEvent
import io.legado.app.core.host.remindpanel.RemindpanelHost
import io.legado.app.core.host.remindpanel.RemindpanelStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 提醒条目装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯内存状态，不读系统时钟、不触碰持久化。
 */
class RemindpanelHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = RemindpanelHost()
        assertEquals(RemindpanelStage.Empty, h.stage)
        assertEquals("", h.state.bookKey)
        assertEquals(0, h.state.unread)
        assertEquals(0, h.state.idleDays)
    }

    @Test
    fun `high unread assembles high priority continue action`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-1", 8, 1, 1_700_000_000_000L))
        assertEquals(RemindpanelStage.Ready, h.stage)
        assertEquals(PanelPriority.HIGH, h.state.priority)
        assertEquals(PanelAction.CONTINUE_READ, h.state.action)
        assertEquals("remind.panel.high", h.state.copyKey)
    }

    @Test
    fun `one unread with no idle days is normal`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-2", 1, 0, 1_700_000_000_000L))
        assertEquals(PanelPriority.NORMAL, h.state.priority)
        assertEquals("remind.panel.normal", h.state.copyKey)
    }

    @Test
    fun `fourteen idle days falls to idle band`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-3", 0, 14, 1_700_000_000_000L))
        assertEquals(PanelPriority.IDLE, h.state.priority)
        assertEquals(PanelAction.OPEN_BOOK, h.state.action)
        assertEquals("remind.panel.idle", h.state.copyKey)
    }

    @Test
    fun `seven idle days with no unread is high`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-4", 0, 7, 1_700_000_000_000L))
        assertEquals(PanelPriority.HIGH, h.state.priority)
        assertEquals(PanelAction.BROWSE_SHELF, h.state.action)
    }

    @Test
    fun `three idle days is normal band`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-5", 0, 3, 1_700_000_000_000L))
        assertEquals(PanelPriority.NORMAL, h.state.priority)
    }

    @Test
    fun `one idle day no unread is low band`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-6", 0, 1, 1_700_000_000_000L))
        assertEquals(PanelPriority.LOW, h.state.priority)
        assertEquals("remind.panel.low", h.state.copyKey)
    }

    @Test
    fun `negative unread clamps to zero and invalid`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-7", -5, 2, 1_700_000_000_000L))
        assertEquals(0, h.state.unread)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PanelMark.INVALID, h.lastMark)
        assertEquals(RemindpanelStage.Degraded, h.stage)
    }

    @Test
    fun `negative idle days clamps to zero and invalid`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-8", 3, -9, 1_700_000_000_000L))
        assertEquals(0, h.state.idleDays)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `unread over cap is clamped and capped`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-9", 5_000, 0, 1_700_000_000_000L))
        assertEquals(999, h.state.unread)
        assertEquals(1, h.stats.cappedCount)
        assertEquals(PanelMark.CAPPED, h.lastMark)
    }

    @Test
    fun `blank book key is rejected and keeps empty entry`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("  ", 4, 1, 1_700_000_000_000L))
        assertEquals(PanelMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("", h.state.bookKey)
        assertEquals(RemindpanelStage.Empty, h.stage)
    }

    @Test
    fun `retire clears matching entry and keeps stats`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-10", 4, 2, 1_700_000_000_000L))
        h.dispatch(RemindpanelEvent.Retire("bk-10"))
        assertEquals(PanelMark.RETIRED, h.lastMark)
        assertEquals(1, h.stats.retiredCount)
        assertEquals("", h.state.bookKey)
    }

    @Test
    fun `retire unknown book key is rejected`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-11", 2, 0, 1_700_000_000_000L))
        h.dispatch(RemindpanelEvent.Retire("bk-xx"))
        assertEquals(PanelMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("bk-11", h.state.bookKey)
    }

    @Test
    fun `reset restores empty defaults`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-12", 6, 8, 1_700_000_000_000L))
        h.dispatch(RemindpanelEvent.Reset)
        assertEquals(RemindpanelStage.Empty, h.stage)
        assertEquals("", h.state.bookKey)
        assertEquals(0, h.state.unread)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded after invalid is not downgraded by later plain`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-13", -1, 0, 1_700_000_000_000L))
        h.dispatch(RemindpanelEvent.Assemble("bk-13", 3, 0, 1_700_000_000_000L))
        assertEquals(RemindpanelStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = RemindpanelHost()
        h.dispatch(RemindpanelEvent.Assemble("bk-14", 2, 1, 1_700_000_000_000L))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["cappedCount"])
        assertFalse(h.stats.snapshot().isEmpty())
    }
}
