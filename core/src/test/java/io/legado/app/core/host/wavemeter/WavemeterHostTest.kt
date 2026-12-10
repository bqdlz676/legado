package io.legado.app.core.host.wavemeter

import io.legado.app.core.host.wavemeter.MeterEvent
import io.legado.app.core.host.wavemeter.MeterMark
import io.legado.app.core.host.wavemeter.MeterStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 帧预算核算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class WavemeterHostTest {

    private fun host() = WavemeterHost()

    private fun define(h: WavemeterHost) {
        h.dispatch(MeterEvent.Define(budgetMs = 16L))
    }

    @Test
    fun `initial state empty with zero counters`() {
        val h = host()
        assertEquals(0, h.state.frames)
        assertEquals(0, h.state.dropped)
        assertEquals(0L, h.state.maxIntervalMs)
        assertFalse(h.state.overBudget)
        assertEquals(MeterStage.Empty, h.stage)
    }

    @Test
    fun `define positive budget lands ready and configured`() {
        val h = host()
        define(h)
        assertTrue(h.state.configured)
        assertEquals(MeterStage.Ready, h.stage)
    }

    @Test
    fun `frame within budget keeps zero dropped`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 10L, nowMs = 0L))
        assertEquals(1, h.state.frames)
        assertEquals(0, h.state.dropped)
        assertEquals(10L, h.state.maxIntervalMs)
        assertFalse(h.state.overBudget)
        assertEquals(MeterMark.PLAIN, h.lastMark)
    }

    @Test
    fun `frame over budget counts dropped and degrades`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 20L, nowMs = 1L))
        assertEquals(1, h.state.frames)
        assertEquals(1, h.state.dropped)
        assertEquals(20L, h.state.maxIntervalMs)
        assertTrue(h.state.overBudget)
        assertEquals(MeterMark.OVER, h.lastMark)
        assertEquals(MeterStage.Degraded, h.stage)
    }

    @Test
    fun `frame exactly at budget is not over`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 16L, nowMs = 2L))
        assertEquals(0, h.state.dropped)
        assertFalse(h.state.overBudget)
    }

    @Test
    fun `max interval tracks largest across feeds`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 10L, nowMs = 3L))
        h.dispatch(MeterEvent.Feed(intervalMs = 22L, nowMs = 4L))
        h.dispatch(MeterEvent.Feed(intervalMs = 15L, nowMs = 5L))
        assertEquals(3, h.state.frames)
        assertEquals(22L, h.state.maxIntervalMs)
    }

    @Test
    fun `over budget frames accumulate dropped count`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 20L, nowMs = 6L))
        h.dispatch(MeterEvent.Feed(intervalMs = 24L, nowMs = 7L))
        assertEquals(2, h.state.dropped)
        assertEquals(2, h.stats.droppedCount)
        assertEquals(2, h.stats.overCount)
    }

    @Test
    fun `negative interval fails and counts invalid`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = -1L, nowMs = 8L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(MeterMark.INVALID, h.lastMark)
        assertEquals(MeterStage.Failed, h.stage)
    }

    @Test
    fun `non positive budget fails`() {
        val h = host()
        h.dispatch(MeterEvent.Define(budgetMs = 0L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(MeterMark.INVALID, h.lastMark)
        assertEquals(MeterStage.Failed, h.stage)
    }

    @Test
    fun `feed before define stays off and empty`() {
        val h = host()
        h.dispatch(MeterEvent.Feed(intervalMs = 12L, nowMs = 9L))
        assertEquals(MeterMark.OFF, h.lastMark)
        assertEquals(MeterStage.Empty, h.stage)
        assertEquals(0, h.stats.feedCount)
    }

    @Test
    fun `close with no frames marks empty`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Close(nowMs = 10L))
        assertEquals(MeterMark.EMPTY, h.lastMark)
        assertEquals(0, h.state.frames)
    }

    @Test
    fun `close after frames retains degraded result`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 20L, nowMs = 11L))
        h.dispatch(MeterEvent.Close(nowMs = 12L))
        assertTrue(h.state.overBudget)
        assertEquals(1, h.state.dropped)
        assertEquals(MeterStage.Degraded, h.stage)
    }

    @Test
    fun `reset clears records and restores empty`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 20L, nowMs = 13L))
        h.dispatch(MeterEvent.Reset)
        assertEquals(0, h.state.frames)
        assertEquals(0, h.state.dropped)
        assertEquals(MeterStage.Empty, h.stage)
    }

    @Test
    fun `reset keeps accumulated feed dropped and event totals`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 20L, nowMs = 14L))
        h.dispatch(MeterEvent.Reset)
        assertEquals(1, h.stats.feedCount)
        assertEquals(1, h.stats.droppedCount)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `failed stage not overwritten by later legal feed`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = -1L, nowMs = 15L))
        h.dispatch(MeterEvent.Feed(intervalMs = 10L, nowMs = 16L))
        assertEquals(MeterStage.Failed, h.stage)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        define(h)
        h.dispatch(MeterEvent.Feed(intervalMs = 10L, nowMs = 17L))
        assertEquals(2, h.stats.eventTotal)
    }
}
