package io.legado.app.core.host.tabroute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D25 路由切换单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 同 Tab 不增栈、跨 Tab 记一次、跨 Tab 复原滚动位置；非法序号落 Failed 不夹紧。
 */
class TabrouteHostTest {

    private fun host() = TabrouteHost()

    @Test
    fun `initial state is empty sentinel`() {
        val h = host()
        assertEquals(TabrouteStage.Empty, h.stage)
        assertEquals("", h.reason)
        assertEquals(0, h.stats.eventTotal)
        assertFalse(h.state.allowed)
    }

    @Test
    fun `cross tab from shelf to explore pushes depth once and restores scroll`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 1, 0, 1L))
        assertEquals(TabrouteStage.Ready, h.stage)
        assertTrue(h.state.allowed)
        assertEquals(0, h.state.fromDepth)
        assertEquals(1, h.state.toDepth)
        assertTrue(h.state.restoreScroll)
        assertEquals(TabrouteMark.CROSS_TAB, h.lastMark)
    }

    @Test
    fun `cross tab from explore to settings increments depth again`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(1, 2, 1, 1L))
        assertEquals(2, h.state.toDepth)
        assertTrue(h.state.restoreScroll)
    }

    @Test
    fun `same tab tap keeps depth and does not restore scroll`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 0, 0, 1L))
        assertEquals(TabrouteStage.Ready, h.stage)
        assertTrue(h.state.allowed)
        assertEquals(0, h.state.toDepth)
        assertFalse(h.state.restoreScroll)
        assertEquals(TabrouteMark.SAME_TAB, h.lastMark)
    }

    @Test
    fun `same tab tap at depth five stays at five`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(2, 2, 5, 1L))
        assertEquals(5, h.state.fromDepth)
        assertEquals(5, h.state.toDepth)
        assertFalse(h.state.restoreScroll)
    }

    @Test
    fun `negative current index fails instead of clamping`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(-1, 1, 0, 1L))
        assertEquals(TabrouteStage.Failed, h.stage)
        assertFalse(h.state.allowed)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `current index above two fails`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(3, 1, 0, 1L))
        assertEquals(TabrouteStage.Failed, h.stage)
        assertEquals(TabrouteMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative requested index fails`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, -2, 0, 1L))
        assertEquals(TabrouteStage.Failed, h.stage)
        assertFalse(h.state.allowed)
    }

    @Test
    fun `requested index above two fails`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 4, 0, 1L))
        assertEquals(TabrouteStage.Failed, h.stage)
    }

    @Test
    fun `negative depth fails and keeps original depth`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 1, -1, 1L))
        assertEquals(TabrouteStage.Failed, h.stage)
        assertEquals(0, h.state.toDepth)
    }

    @Test
    fun `failed stage rejects later inspect events`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(-1, 1, 0, 1L))
        h.dispatch(TabrouteEvent.Inspect(0, 1, 0, 1L))
        assertEquals(TabrouteStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 1, 0, 1L))
        h.dispatch(TabrouteEvent.Reset)
        assertEquals(TabrouteStage.Empty, h.stage)
        assertEquals(0, h.state.toDepth)
        assertEquals("", h.reason)
    }

    @Test
    fun `cross tab from settings back to shelf records one entry`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(2, 0, 3, 1L))
        assertEquals(4, h.state.toDepth)
        assertTrue(h.state.restoreScroll)
    }

    @Test
    fun `three repeated same taps never grow the stack`() {
        val h = host()
        repeat(3) { h.dispatch(TabrouteEvent.Inspect(1, 1, 2, 1L)) }
        assertEquals(2, h.state.toDepth)
        assertEquals(3, h.stats.sameCount)
    }

    @Test
    fun `depth sixteen after push stays ready`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 1, 15, 1L))
        assertEquals(TabrouteStage.Ready, h.stage)
        assertEquals(16, h.state.toDepth)
    }

    @Test
    fun `depth seventeen after push degrades`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 1, 16, 1L))
        assertEquals(TabrouteStage.Degraded, h.stage)
        assertEquals(17, h.state.toDepth)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `stats tally same cross and invalid separately`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 0, 0, 1L))
        h.dispatch(TabrouteEvent.Inspect(0, 1, 0, 1L))
        h.dispatch(TabrouteEvent.Inspect(1, 2, 1, 1L))
        h.dispatch(TabrouteEvent.Inspect(9, 2, 1, 1L))
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.sameCount)
        assertEquals(2, h.stats.crossCount)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 1, 0, 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["crossCount"])
        val emptySnap = TabrouteStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed decision never restores scroll`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(0, 3, 2, 1L))
        assertFalse(h.state.restoreScroll)
        assertFalse(h.state.allowed)
    }

    @Test
    fun `boundary valid tabs two and two are same tab`() {
        val h = host()
        h.dispatch(TabrouteEvent.Inspect(2, 2, 4, 1L))
        assertEquals(TabrouteStage.Ready, h.stage)
        assertEquals(TabrouteMark.SAME_TAB, h.lastMark)
        assertEquals(4, h.state.toDepth)
    }
}
