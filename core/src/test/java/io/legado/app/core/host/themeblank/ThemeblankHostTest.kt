package io.legado.app.core.host.themeblank

import io.legado.app.core.host.themeblank.BkEvent
import io.legado.app.core.host.themeblank.BkMark
import io.legado.app.core.host.themeblank.BkReason
import io.legado.app.core.host.themeblank.BkStage
import io.legado.app.core.host.themeblank.ThemeblankHost
import io.legado.app.core.host.themeblank.ThemeblankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题空态兜底单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ThemeblankHostTest {

    private fun blank(reason: BkReason, nowMs: Long = 1000L): ThemeblankHost {
        val h = ThemeblankHost()
        h.dispatch(BkEvent.Blank(reason = reason, nowMs = nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with no fallbacks`() {
        val h = ThemeblankHost()
        assertEquals(BkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.blanked)
    }

    @Test
    fun `theme empty reports empty copy key and silk fallback pair`() {
        val h = blank(BkReason.THEME_EMPTY)
        val e = h.state.entries[0]
        assertEquals("theme.blank.empty", e.copyKey)
        assertEquals(0x2A241C, e.fallbackFg)
        assertEquals(0xF2EAD8, e.fallbackBg)
        assertEquals(BkStage.Empty, h.stage)
    }

    @Test
    fun `illegal color reports failed stage and warm warning fallback`() {
        val h = blank(BkReason.ILLEGAL_COLOR)
        val e = h.state.entries[0]
        assertEquals("theme.blank.illegal", e.copyKey)
        assertEquals(0x5A1A1A, e.fallbackFg)
        assertEquals(0xF7ECEC, e.fallbackBg)
        assertEquals(BkStage.Failed, h.stage)
    }

    @Test
    fun `low contrast reports degraded stage and blue gray fallback`() {
        val h = blank(BkReason.LOW_CONTRAST)
        val e = h.state.entries[0]
        assertEquals("theme.blank.low_contrast", e.copyKey)
        assertEquals(0x1F2A44, e.fallbackFg)
        assertEquals(0xE8ECF4, e.fallbackBg)
        assertEquals(BkStage.Degraded, h.stage)
    }

    @Test
    fun `three fallback pairs are pairwise distinct`() {
        val empty = blank(BkReason.THEME_EMPTY).state.entries[0]
        val illegal = blank(BkReason.ILLEGAL_COLOR).state.entries[0]
        val low = blank(BkReason.LOW_CONTRAST).state.entries[0]
        assertTrue(empty.fallbackFg != illegal.fallbackFg)
        assertTrue(illegal.fallbackBg != low.fallbackBg)
        assertTrue(empty.copyKey != illegal.copyKey)
        assertTrue(illegal.copyKey != low.copyKey)
    }

    @Test
    fun `after failed stage further blank events are rejected`() {
        val h = blank(BkReason.ILLEGAL_COLOR)
        h.dispatch(BkEvent.Blank(BkReason.THEME_EMPTY, 2L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BkMark.REJECTED, h.lastMark)
        assertEquals(1, h.state.entries.size)
    }

    @Test
    fun `negative now ms moves host to failed stage`() {
        val h = ThemeblankHost()
        h.dispatch(BkEvent.Blank(BkReason.THEME_EMPTY, -1L))
        assertEquals(BkStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = blank(BkReason.LOW_CONTRAST)
        h.dispatch(BkEvent.Reset)
        assertEquals(BkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `later low contrast blank overrides stage to degraded`() {
        val h = blank(BkReason.THEME_EMPTY)
        h.dispatch(BkEvent.Blank(BkReason.LOW_CONTRAST, 2L))
        assertEquals(BkStage.Degraded, h.stage)
        assertEquals(2, h.state.blanked)
    }

    @Test
    fun `all fallback colors stay within packed rgb range`() {
        val empty = blank(BkReason.THEME_EMPTY).state.entries[0]
        val illegal = blank(BkReason.ILLEGAL_COLOR).state.entries[0]
        val low = blank(BkReason.LOW_CONTRAST).state.entries[0]
        for (color in listOf(empty.fallbackFg, empty.fallbackBg, illegal.fallbackFg, illegal.fallbackBg, low.fallbackFg, low.fallbackBg)) {
            assertTrue(color in 0..0xFFFFFF)
        }
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = blank(BkReason.LOW_CONTRAST)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["fallbackCount"])
        val emptySnap = ThemeblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
