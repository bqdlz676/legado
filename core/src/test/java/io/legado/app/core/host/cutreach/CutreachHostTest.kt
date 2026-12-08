package io.legado.app.core.host.cutreach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拇指可达纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CutreachHostTest {

    private fun host() = CutreachHost()

    private fun reach(h: CutreachHost, span: Int, tiers: Int, thumb: Int, nowMs: Long = 0L) {
        h.dispatch(ReachEvent.Reach(spanWidth = span, tierCount = tiers, thumbWidth = thumb, nowMs = nowMs))
    }

    @Test
    fun `initial state empty with zero reach`() {
        val h = host()
        assertEquals(0, h.state.reachWidth)
        assertEquals(0, h.state.gap)
        assertTrue(!h.state.overlap)
        assertEquals(ReachStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `even reach with safe gap fits ready`() {
        val h = host()
        reach(h, 320, 4, 40)
        assertEquals(80, h.state.reachWidth)
        assertEquals(40, h.state.gap)
        assertTrue(!h.state.overlap)
        assertEquals(6, h.state.suggestedTiers)
        assertEquals(ReachMark.READY, h.lastMark)
        assertEquals(ReachStage.Ready, h.stage)
    }

    @Test
    fun `tight slot below gap threshold overlaps`() {
        val h = host()
        reach(h, 120, 4, 30)
        assertEquals(30, h.state.reachWidth)
        assertEquals(0, h.state.gap)
        assertTrue(h.state.overlap)
        assertEquals(ReachMark.OVERLAP, h.lastMark)
        assertEquals("reach-overlap", h.lastHint)
        assertEquals(ReachStage.Degraded, h.stage)
    }

    @Test
    fun `gap exactly eight is not overlap`() {
        val h = host()
        reach(h, 76, 2, 30)
        assertEquals(38, h.state.reachWidth)
        assertEquals(8, h.state.gap)
        assertTrue(!h.state.overlap)
        assertEquals(ReachStage.Ready, h.stage)
    }

    @Test
    fun `zero span lands empty`() {
        val h = host()
        reach(h, 0, 4, 30)
        assertEquals(0, h.state.reachWidth)
        assertEquals(ReachMark.SPAN_ZERO, h.lastMark)
        assertEquals("reach-span-zero", h.lastHint)
        assertEquals(ReachStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero tiers lands empty`() {
        val h = host()
        reach(h, 320, 0, 30)
        assertEquals(0, h.state.reachWidth)
        assertEquals(ReachMark.TIERS_ZERO, h.lastMark)
        assertEquals("reach-no-tiers", h.lastHint)
        assertEquals(ReachStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `negative span fails`() {
        val h = host()
        reach(h, -1, 4, 30)
        assertEquals(ReachMark.INVALID, h.lastMark)
        assertEquals(ReachStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative tiers fails`() {
        val h = host()
        reach(h, 320, -1, 30)
        assertEquals(ReachStage.Failed, h.stage)
        assertEquals(ReachMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative thumb fails`() {
        val h = host()
        reach(h, 320, 4, -1)
        assertEquals(ReachStage.Failed, h.stage)
        assertEquals(ReachMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `suggested tiers bottoms out at one`() {
        val h = host()
        reach(h, 10, 2, 4)
        assertEquals(5, h.state.reachWidth)
        assertEquals(1, h.state.suggestedTiers)
    }

    @Test
    fun `suggested tiers divides flooring`() {
        val h = host()
        reach(h, 240, 3, 32)
        assertEquals(80, h.state.reachWidth)
        assertEquals(6, h.state.suggestedTiers)
    }

    @Test
    fun `reset restores empty`() {
        val h = host()
        reach(h, 320, 4, 40)
        h.dispatch(ReachEvent.Reset)
        assertEquals(0, h.state.reachWidth)
        assertEquals(0, h.state.suggestedTiers)
        assertTrue(!h.state.overlap)
        assertEquals(ReachStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        reach(h, 320, 4, 40)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["okCount"])
        assertEquals(0, snap["overlapCount"])
        assertEquals(80, snap["reachTotal"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `overlap counters accumulate across reaches`() {
        val h = host()
        reach(h, 120, 4, 30)
        reach(h, 80, 2, 50)
        assertEquals(2, h.stats.overlapCount)
        assertEquals(0, h.stats.okCount)
    }

    @Test
    fun `thumb wider than reach gives negative gap`() {
        val h = host()
        reach(h, 80, 2, 50)
        assertEquals(40, h.state.reachWidth)
        assertEquals(-10, h.state.gap)
        assertTrue(h.state.overlap)
    }

    @Test
    fun `failed reach keeps previous valid slot`() {
        val h = host()
        reach(h, 320, 4, 40)
        reach(h, -9, 4, 40)
        assertEquals(320, h.state.spanWidth)
        assertEquals(80, h.state.reachWidth)
        assertEquals(ReachStage.Failed, h.stage)
    }
}
