package io.legado.app.core.host.ringblank

import io.legado.app.core.host.ringblank.BlankCause
import io.legado.app.core.host.ringblank.RingblankEvent
import io.legado.app.core.host.ringblank.RingblankMark
import io.legado.app.core.host.ringblank.RingblankStage
import io.legado.app.core.host.ringblank.RingblankStats
import io.legado.app.core.host.ringblank.RingblankHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环上空态单测：三种空态归因、文案键、建议键与正常支路全部断言具体值。
 */
class RingblankHostTest {

    private val nowMs: Long = 1_700_000_000_000L

    private fun evaluate(progress: Int, total: Int, loaded: Boolean): RingblankHost {
        val h = RingblankHost()
        h.dispatch(RingblankEvent.Evaluate(progress, total, loaded, nowMs))
        return h
    }

    @Test
    fun `fresh host starts empty with normal cause`() {
        val h = RingblankHost()
        assertEquals(RingblankStage.Empty, h.stage)
        assertEquals(BlankCause.Normal, h.state.cause)
        assertFalse(h.state.shown)
    }

    @Test
    fun `not loaded reports wait load copy and suggestion`() {
        val h = evaluate(0, 100, false)
        assertEquals(BlankCause.NotLoaded, h.state.cause)
        assertEquals("blank.ring.not_loaded", h.state.copyKey)
        assertEquals("suggestion.ring.wait_load", h.state.suggestionKey)
        assertTrue(h.state.shown)
        assertEquals(RingblankStage.Empty, h.stage)
        assertEquals(1, h.stats.notLoadedCount)
    }

    @Test
    fun `loaded zero progress reports open first copy and suggestion`() {
        val h = evaluate(0, 100, true)
        assertEquals(BlankCause.ZeroProgress, h.state.cause)
        assertEquals("blank.ring.zero_progress", h.state.copyKey)
        assertEquals("suggestion.ring.open_first", h.state.suggestionKey)
        assertTrue(h.state.shown)
        assertEquals(RingblankStage.Empty, h.stage)
        assertEquals(1, h.stats.zeroCount)
    }

    @Test
    fun `progress beyond total reports recheck source copy and suggestion`() {
        val h = evaluate(120, 100, true)
        assertEquals(BlankCause.BeyondTotal, h.state.cause)
        assertEquals("blank.ring.beyond_total", h.state.copyKey)
        assertEquals("suggestion.ring.recheck_source", h.state.suggestionKey)
        assertTrue(h.state.shown)
        assertEquals(RingblankStage.Degraded, h.stage)
        assertEquals(1, h.stats.beyondCount)
    }

    @Test
    fun `normal reading state hides blank copy`() {
        val h = evaluate(50, 100, true)
        assertEquals(BlankCause.Normal, h.state.cause)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestionKey)
        assertFalse(h.state.shown)
        assertEquals(RingblankStage.Ready, h.stage)
        assertEquals(1, h.stats.normalCount)
    }

    @Test
    fun `zero total with zero progress falls back to zero progress blank`() {
        val h = evaluate(0, 0, true)
        assertEquals(BlankCause.ZeroProgress, h.state.cause)
        assertTrue(h.state.shown)
    }

    @Test
    fun `negative progress counts invalid and clamps to zero`() {
        val h = evaluate(-3, 100, true)
        assertEquals(RingblankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BlankCause.ZeroProgress, h.state.cause)
    }

    @Test
    fun `negative total counts invalid and degrades`() {
        val h = evaluate(5, -1, true)
        assertEquals(RingblankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BlankCause.BeyondTotal, h.state.cause)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = evaluate(50, 100, true)
        h.dispatch(RingblankEvent.DataMissing("环状态源断了"))
        assertEquals(RingblankStage.Failed, h.stage)
        assertEquals("环状态源断了", h.reason)
    }

    @Test
    fun `reset restores empty state`() {
        val h = evaluate(50, 100, true)
        h.dispatch(RingblankEvent.Reset)
        assertEquals(RingblankStage.Empty, h.stage)
        assertEquals(BlankCause.Normal, h.state.cause)
    }

    @Test
    fun `all three blank causes mark shown true`() {
        val notLoaded = evaluate(0, 100, false)
        val zero = evaluate(0, 100, true)
        val beyond = evaluate(120, 100, true)
        assertTrue(notLoaded.state.shown)
        assertTrue(zero.state.shown)
        assertTrue(beyond.state.shown)
    }

    @Test
    fun `normal state keeps empty copy and suggestion keys`() {
        val h = evaluate(1, 10, true)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestionKey)
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = evaluate(50, 100, true)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val empty = RingblankStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
