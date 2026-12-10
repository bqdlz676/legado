package io.legado.app.core.host.readerchrome

import io.legado.app.core.host.readerchrome.ChromeEvent
import io.legado.app.core.host.readerchrome.ChromeMark
import io.legado.app.core.host.readerchrome.ChromeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读页栏位显隐状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReaderChromeHostTest {

    private fun host() = ReaderChromeHost()

    @Test
    fun `default both bars visible and stage empty`() {
        val h = host()
        assertTrue(h.state.topVisible)
        assertTrue(h.state.bottomVisible)
        assertNull(h.state.autoHideAtMs)
        assertFalse(h.state.suppressed)
        assertEquals(ChromeStage.Empty, h.stage)
    }

    @Test
    fun `hide then show restores both bars`() {
        val h = host()
        h.dispatch(ChromeEvent.Hide)
        assertFalse(h.state.topVisible)
        assertFalse(h.state.bottomVisible)
        h.dispatch(ChromeEvent.Show)
        assertTrue(h.state.topVisible)
        assertTrue(h.state.bottomVisible)
        assertEquals(ChromeStage.Ready, h.stage)
    }

    @Test
    fun `toggle flips both bars together`() {
        val h = host()
        h.dispatch(ChromeEvent.Toggle)
        assertFalse(h.state.topVisible)
        assertFalse(h.state.bottomVisible)
        h.dispatch(ChromeEvent.Toggle)
        assertTrue(h.state.topVisible)
        assertTrue(h.state.bottomVisible)
    }

    @Test
    fun `schedule hide before expiry tick keeps bars visible`() {
        val h = host()
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = 500L))
        assertEquals(1500L, h.state.autoHideAtMs)
        h.dispatch(ChromeEvent.Tick(nowMs = 1200L))
        assertTrue(h.state.topVisible)
        assertTrue(h.state.bottomVisible)
        assertEquals(0, h.stats.autoHiddenCount)
    }

    @Test
    fun `tick at expiry auto hides and counts auto hidden`() {
        val h = host()
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = 500L))
        h.dispatch(ChromeEvent.Tick(nowMs = 1500L))
        assertFalse(h.state.topVisible)
        assertFalse(h.state.bottomVisible)
        assertNull(h.state.autoHideAtMs)
        assertEquals(1, h.stats.autoHiddenCount)
        assertEquals(ChromeMark.AUTO_HIDDEN, h.lastMark)
    }

    @Test
    fun `auto hidden once and later tick does not repeat count`() {
        val h = host()
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = 500L))
        h.dispatch(ChromeEvent.Tick(nowMs = 1500L))
        h.dispatch(ChromeEvent.Tick(nowMs = 1800L))
        assertEquals(1, h.stats.autoHiddenCount)
        assertFalse(h.state.topVisible)
    }

    @Test
    fun `suppress true blocks show hide toggle and counts suppressed`() {
        val h = host()
        h.dispatch(ChromeEvent.Suppress(on = true))
        h.dispatch(ChromeEvent.Hide)
        assertTrue(h.state.topVisible)
        assertTrue(h.state.bottomVisible)
        h.dispatch(ChromeEvent.Show)
        assertTrue(h.state.topVisible)
        assertTrue(h.state.bottomVisible)
        h.dispatch(ChromeEvent.Toggle)
        assertTrue(h.state.topVisible)
        assertTrue(h.state.bottomVisible)
        assertEquals(3, h.stats.rejectedCount)
        assertEquals(3, h.stats.suppressedCount)
        assertEquals(ChromeMark.SUPPRESSED, h.lastMark)
    }

    @Test
    fun `suppress false releases bar actions`() {
        val h = host()
        h.dispatch(ChromeEvent.Suppress(on = true))
        h.dispatch(ChromeEvent.Hide)
        assertTrue(h.state.topVisible)
        h.dispatch(ChromeEvent.Suppress(on = false))
        h.dispatch(ChromeEvent.Hide)
        assertFalse(h.state.topVisible)
        assertFalse(h.state.bottomVisible)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `schedule hide within 800ms deferred keeps old expiry`() {
        val h = host()
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = 500L))
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 1200L, delayMs = 900L))
        assertEquals(1500L, h.state.autoHideAtMs)
        assertEquals(1, h.stats.deferredCount)
        assertEquals(ChromeMark.DEFERRED, h.lastMark)
        assertEquals(ChromeStage.Degraded, h.stage)
    }

    @Test
    fun `schedule hide after 800ms reschedules new expiry`() {
        val h = host()
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = 500L))
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 2000L, delayMs = 900L))
        assertEquals(2900L, h.state.autoHideAtMs)
        assertEquals(0, h.stats.deferredCount)
    }

    @Test
    fun `hide already hidden is idempotent without auto hidden count`() {
        val h = host()
        h.dispatch(ChromeEvent.Hide)
        h.dispatch(ChromeEvent.Hide)
        assertEquals(ChromeMark.IDEMPOTENT, h.lastMark)
        assertEquals(0, h.stats.autoHiddenCount)
        assertFalse(h.state.topVisible)
    }

    @Test
    fun `negative delay settles failed and counts invalid`() {
        val h = host()
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = -1L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ChromeMark.INVALID, h.lastMark)
        assertEquals(ChromeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset restores defaults and empty stage`() {
        val h = host()
        h.dispatch(ChromeEvent.Hide)
        h.dispatch(ChromeEvent.Suppress(on = true))
        h.dispatch(ChromeEvent.Reset)
        assertTrue(h.state.topVisible)
        assertTrue(h.state.bottomVisible)
        assertFalse(h.state.suppressed)
        assertNull(h.state.autoHideAtMs)
        assertEquals(ChromeStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero placeholder and clamped counts`() {
        val h = host()
        h.dispatch(ChromeEvent.Toggle)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["placeholderCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(1, snap["eventTotal"])
    }

    @Test
    fun `failed stage holds and tick plain before expiry`() {
        val h = host()
        h.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = -1L))
        h.dispatch(ChromeEvent.Toggle)
        h.dispatch(ChromeEvent.Show)
        assertEquals(ChromeStage.Failed, h.stage)

        val g = host()
        g.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = 500L))
        g.dispatch(ChromeEvent.Tick(nowMs = 1200L))
        assertEquals(ChromeMark.PLAIN, g.lastMark)
        assertEquals(1500L, g.state.autoHideAtMs)
    }

    @Test
    fun `event total and hints`() {
        val h = host()
        h.dispatch(ChromeEvent.Toggle)
        h.dispatch(ChromeEvent.Toggle)
        assertEquals(2, h.stats.eventTotal)

        val s = host()
        s.dispatch(ChromeEvent.Suppress(on = true))
        s.dispatch(ChromeEvent.Hide)
        assertEquals("suppressed", s.lastHint)

        val id = host()
        id.dispatch(ChromeEvent.Hide)
        id.dispatch(ChromeEvent.Hide)
        assertEquals("already-hidden", id.lastHint)

        val d = host()
        d.dispatch(ChromeEvent.ScheduleHide(atMs = 1000L, delayMs = 500L))
        d.dispatch(ChromeEvent.ScheduleHide(atMs = 1200L, delayMs = 900L))
        assertEquals("deferred-within-window", d.lastHint)
    }
}
