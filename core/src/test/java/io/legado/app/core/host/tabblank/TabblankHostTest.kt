package io.legado.app.core.host.tabblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页签空态判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 三种空态文案键与建议键直接钉死在断言里，判定优先级按无页签 → 全隐藏 → 页高过小。
 */
class TabblankHostTest {

    private fun host() = TabblankHost()

    @Test
    fun `initial state is empty with blank copy keys`() {
        val h = host()
        assertEquals(TabblankStage.Empty, h.stage)
        assertEquals("", h.state.presentation.copyKey)
        assertEquals("", h.state.presentation.suggestion)
    }

    @Test
    fun `zero count reports none copy and hint`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(0, 300, 0, 1L))
        assertEquals(TabblankStage.Empty, h.stage)
        assertEquals("tab.blank.none", h.state.presentation.copyKey)
        assertEquals("tab.blank.none.hint", h.state.presentation.suggestion)
        assertEquals(TabblankMark.NONE, h.lastMark)
        assertEquals(1, h.stats.noneCount)
    }

    @Test
    fun `all hidden reports all hidden copy and hint`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(3, 300, 3, 1L))
        assertEquals(TabblankStage.Empty, h.stage)
        assertEquals("tab.blank.all_hidden", h.state.presentation.copyKey)
        assertEquals("tab.blank.all_hidden.hint", h.state.presentation.suggestion)
        assertEquals(TabblankMark.ALL_HIDDEN, h.lastMark)
        assertEquals(1, h.stats.allHiddenCount)
    }

    @Test
    fun `short page height reports too short copy and hint`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(2, 20, 0, 1L))
        assertEquals(TabblankStage.Degraded, h.stage)
        assertEquals("tab.blank.too_short", h.state.presentation.copyKey)
        assertEquals("tab.blank.too_short.hint", h.state.presentation.suggestion)
        assertEquals(TabblankMark.TOO_SHORT, h.lastMark)
        assertEquals(1, h.stats.tooShortCount)
    }

    @Test
    fun `visible tabs with enough height stay ready with blank keys`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(3, 300, 1, 1L))
        assertEquals(TabblankStage.Ready, h.stage)
        assertEquals("", h.state.presentation.copyKey)
        assertEquals("", h.state.presentation.suggestion)
        assertEquals(TabblankMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `negative count fails with reason`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(-1, 300, 0, 1L))
        assertEquals(TabblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `hidden count above count fails`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(2, 300, 3, 1L))
        assertEquals(TabblankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative hidden count fails`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(2, 300, -1, 1L))
        assertEquals(TabblankStage.Failed, h.stage)
    }

    @Test
    fun `negative page height fails`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(2, -1, 0, 1L))
        assertEquals(TabblankStage.Failed, h.stage)
        assertEquals(TabblankMark.INVALID, h.lastMark)
    }

    @Test
    fun `failed stage rejects later inspect events`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(-1, 300, 0, 1L))
        h.dispatch(TabblankEvent.Inspect(2, 300, 0, 1L))
        assertEquals(TabblankStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(0, 300, 0, 1L))
        h.dispatch(TabblankEvent.Reset)
        assertEquals(TabblankStage.Empty, h.stage)
        assertEquals("", h.state.presentation.copyKey)
    }

    @Test
    fun `zero count beats short height in priority`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(0, 10, 0, 1L))
        assertEquals(TabblankStage.Empty, h.stage)
        assertEquals("tab.blank.none", h.state.presentation.copyKey)
    }

    @Test
    fun `all hidden beats short height in priority`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(2, 10, 2, 1L))
        assertEquals(TabblankStage.Empty, h.stage)
        assertEquals("tab.blank.all_hidden", h.state.presentation.copyKey)
    }

    @Test
    fun `height at minimum thirty six stays ready`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(2, 36, 0, 1L))
        assertEquals(TabblankStage.Ready, h.stage)
    }

    @Test
    fun `height one below minimum goes too short`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(2, 35, 0, 1L))
        assertEquals(TabblankStage.Degraded, h.stage)
        assertEquals("tab.blank.too_short", h.state.presentation.copyKey)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(TabblankEvent.Inspect(0, 300, 0, 1L))
        h.dispatch(TabblankEvent.Inspect(3, 300, 3, 1L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["noneCount"])
        val emptySnap = TabblankStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
