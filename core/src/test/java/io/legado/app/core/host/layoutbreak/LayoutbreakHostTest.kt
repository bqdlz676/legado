package io.legado.app.core.host.layoutbreak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 断行点计算纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LayoutbreakHostTest {

    private fun host() = LayoutbreakHost()

    private fun widths(n: Int, w: Int = 1): List<Int> = List(n) { w }

    private fun define(h: LayoutbreakHost, limit: Int = 4) {
        h.dispatch(BreakEvent.Define(maxWidth = limit, nowMs = 0L))
    }

    @Test
    fun `initial state empty with zero counters`() {
        val h = host()
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.breakCount)
        assertFalse(h.state.oversize)
        assertEquals(BreakStage.Empty, h.stage)
    }

    @Test
    fun `define limit lands ready and configured`() {
        val h = host()
        define(h)
        assertTrue(h.state.configured)
        assertEquals(4, h.state.maxWidth)
        // define 后尚未 plan，segments 为空，refreshStage 落 Empty（LayoutbreakHost.kt refreshStage：segments.isEmpty() → Empty）。
        assertEquals(BreakStage.Empty, h.stage)
    }

    @Test
    fun `single line fits in one segment`() {
        val h = host()
        define(h)
        h.dispatch(BreakEvent.Plan(text = "你好", widths = widths(2), nowMs = 1L))
        assertEquals(1, h.state.segmentCount)
        assertEquals(0, h.state.breakCount)
        assertEquals(2, h.state.segments[0].width)
        assertEquals(0, h.state.segments[0].start)
        assertEquals(2, h.state.segments[0].end)
    }

    @Test
    fun `greedy wraps at width limit`() {
        val h = host()
        define(h, limit = 3)
        h.dispatch(BreakEvent.Plan(text = "一二三四五六", widths = widths(6), nowMs = 2L))
        assertEquals(2, h.state.segmentCount)
        assertEquals(1, h.state.breakCount)
        assertEquals(3, h.state.segments[0].end)
        assertEquals(3, h.state.segments[1].start)
        assertEquals(6, h.state.segments[1].end)
    }

    @Test
    fun `head forbidden punctuation pulled to previous line`() {
        val h = host()
        define(h, limit = 2)
        h.dispatch(BreakEvent.Plan(text = "你好，世界", widths = widths(5), nowMs = 3L))
        assertEquals(2, h.state.segmentCount)
        assertEquals(0, h.state.segments[0].start)
        assertEquals(3, h.state.segments[0].end)
        assertEquals(1, h.stats.headAdjust)
        // lastMark 在断行循环内逐段覆盖（LayoutbreakHost.kt L142-147），末段无调整落 PLAIN；headAdjust 累计仍为 1。
        assertEquals(BreakMark.PLAIN, h.lastMark)
    }

    @Test
    fun `tail open bracket pushed to next line`() {
        val h = host()
        define(h, limit = 2)
        h.dispatch(BreakEvent.Plan(text = "他（说什么）", widths = widths(6), nowMs = 4L))
        assertEquals(1, h.state.segments[0].end)
        assertEquals(1, h.state.segments[1].start)
        assertEquals(1, h.stats.tailAdjust)
        // lastMark 逐段覆盖（L142-147）；末段尾闭括号「）」触发行首禁闭记 HEAD，故末标 HEAD 而非 TAIL。
        assertEquals(BreakMark.HEAD, h.lastMark)
    }

    @Test
    fun `widths size mismatch fails and counts invalid`() {
        val h = host()
        define(h)
        h.dispatch(BreakEvent.Plan(text = "长短不一", widths = listOf(1, 1), nowMs = 5L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BreakMark.INVALID, h.lastMark)
        assertEquals(BreakStage.Failed, h.stage)
    }

    @Test
    fun `non positive limit fails`() {
        val h = host()
        h.dispatch(BreakEvent.Define(maxWidth = 0, nowMs = 6L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BreakStage.Failed, h.stage)
    }

    @Test
    fun `non positive char width fails`() {
        val h = host()
        define(h)
        h.dispatch(BreakEvent.Plan(text = "甲乙", widths = listOf(1, 0), nowMs = 7L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(BreakStage.Failed, h.stage)
    }

    @Test
    fun `empty text plans zero segments and marks empty`() {
        val h = host()
        define(h)
        h.dispatch(BreakEvent.Plan(text = "", widths = emptyList(), nowMs = 8L))
        assertEquals(0, h.state.segmentCount)
        assertEquals(BreakMark.EMPTY, h.lastMark)
    }

    @Test
    fun `oversize char forced break degrades`() {
        val h = host()
        define(h, limit = 3)
        h.dispatch(BreakEvent.Plan(text = "甲", widths = listOf(5), nowMs = 9L))
        assertTrue(h.state.oversize)
        assertEquals(BreakStage.Degraded, h.stage)
        assertEquals(1, h.stats.oversizeCount)
        assertEquals(1, h.state.segmentCount)
    }

    @Test
    fun `plan before define stays off`() {
        val h = host()
        h.dispatch(BreakEvent.Plan(text = "甲乙", widths = listOf(1, 1), nowMs = 10L))
        assertEquals(BreakMark.OFF, h.lastMark)
        assertEquals(BreakStage.Empty, h.stage)
        assertEquals(0, h.stats.planCount)
    }

    @Test
    fun `reset clears segments and restores empty`() {
        val h = host()
        define(h, limit = 3)
        h.dispatch(BreakEvent.Plan(text = "一二三四五六", widths = widths(6), nowMs = 11L))
        h.dispatch(BreakEvent.Reset)
        assertEquals(0, h.state.segmentCount)
        assertEquals(0, h.state.breakCount)
        assertEquals(BreakStage.Empty, h.stage)
    }

    @Test
    fun `segments are contiguous and cover whole text`() {
        val h = host()
        define(h, limit = 2)
        h.dispatch(BreakEvent.Plan(text = "春夏秋冬四季", widths = widths(6), nowMs = 12L))
        var cursor = 0
        for (seg in h.state.segments) {
            assertEquals(cursor, seg.start)
            cursor = seg.end
        }
        assertEquals(6, cursor)
    }

    @Test
    fun `close with no segments marks empty`() {
        val h = host()
        define(h)
        h.dispatch(BreakEvent.Close(nowMs = 13L))
        assertEquals(BreakMark.EMPTY, h.lastMark)
        assertEquals(0, h.state.segmentCount)
    }

    @Test
    fun `reset keeps plan and segment tally`() {
        val h = host()
        define(h, limit = 3)
        h.dispatch(BreakEvent.Plan(text = "一二三四五六", widths = widths(6), nowMs = 11L))
        h.dispatch(BreakEvent.Reset)
        assertEquals(1, h.stats.planCount)
        assertEquals(2, h.stats.segmentCount)
    }

    @Test
    fun `reset keeps head and tail adjustment tally`() {
        val h = host()
        define(h, limit = 2)
        h.dispatch(BreakEvent.Plan(text = "你好，世界", widths = widths(5), nowMs = 3L))
        h.dispatch(BreakEvent.Reset)
        assertEquals(1, h.stats.headAdjust)
        assertEquals(0, h.stats.tailAdjust)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = host()
        define(h)
        h.dispatch(BreakEvent.Plan(text = "甲", widths = listOf(1), nowMs = 1L))
        h.dispatch(BreakEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `fresh host stats snapshot all zero`() {
        val snap = host().stats.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["planCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `snapshot exposes stable seven keys`() {
        val h = host()
        define(h)
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertTrue(snap.containsKey("headAdjust"))
        assertTrue(snap.containsKey("oversizeCount"))
    }
}
