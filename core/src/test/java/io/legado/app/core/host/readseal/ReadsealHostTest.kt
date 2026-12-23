package io.legado.app.core.host.readseal

import io.legado.app.core.host.readseal.ReadsealEvent
import io.legado.app.core.host.readseal.ReadsealHost
import io.legado.app.core.host.readseal.ReadsealMark
import io.legado.app.core.host.readseal.ReadsealStage
import io.legado.app.core.host.readseal.ReadsealStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读印状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadsealHostTest {

    @Test
    fun `fresh host starts empty with default gap`() {
        val h = ReadsealHost()
        assertEquals(ReadsealStage.Empty, h.stage)
        assertTrue(h.state.dots.isEmpty())
        assertEquals(12f, h.state.sealGap, 1e-4f)
    }

    @Test
    fun `three chapters yield one seal dot at index zero`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 3, annotatedCount = 0))
        assertEquals(1, h.state.dots.size)
        assertEquals(0, h.state.dots[0].index)
        assertFalse(h.state.dots[0].annotated)
        assertEquals(ReadsealStage.Ready, h.stage)
    }

    @Test
    fun `four chapters yield two dots by ceiling`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 4, annotatedCount = 0))
        assertEquals(2, h.state.dots.size)
        assertEquals(0, h.state.dots[0].index)
        assertEquals(1, h.state.dots[1].index)
    }

    @Test
    fun `non positive chapter count rejects and leaves no dots`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 0, annotatedCount = 0))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadsealMark.REJECTED, h.lastMark)
        assertTrue(h.state.dots.isEmpty())
        assertEquals(ReadsealStage.Empty, h.stage)
    }

    @Test
    fun `annotated chapter marks its dot and records marked count`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 6, annotatedCount = 1))
        assertTrue(h.state.dots[0].annotated)
        assertFalse(h.state.dots[1].annotated)
        assertEquals(1, h.stats.markedCount)
        assertEquals(ReadsealMark.MARKED, h.lastMark)
        assertEquals(ReadsealStage.Degraded, h.stage)
    }

    @Test
    fun `annotated count above chapter count coerces down`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 3, annotatedCount = 99))
        assertTrue(h.state.dots[0].annotated)
    }

    @Test
    fun `gap below lower bound and above upper bound are clamped`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.SetGap(2f))
        assertEquals(4f, h.state.sealGap, 1e-4f)
        h.dispatch(ReadsealEvent.SetGap(30f))
        assertEquals(24f, h.state.sealGap, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadsealStage.Degraded, h.stage)
    }

    @Test
    fun `more than forty dots keep only the last forty`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 123, annotatedCount = 0))
        assertEquals(40, h.state.dots.size)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(ReadsealMark.TRIMMED, h.lastMark)
        assertEquals(1, h.state.dots.first().index)
        assertEquals(40, h.state.dots.last().index)
    }

    @Test
    fun `gap inside range stays plain`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.SetGap(10f))
        assertEquals(10f, h.state.sealGap, 1e-4f)
        assertEquals(ReadsealMark.PLAIN, h.lastMark)
    }

    @Test
    fun `nine chapters number dots from zero`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 9, annotatedCount = 0))
        assertEquals(3, h.state.dots.size)
        assertEquals(listOf(0, 1, 2), h.state.dots.map { it.index })
    }

    @Test
    fun `non finite gap is rejected`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.SetGap(Float.NaN))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(12f, h.state.sealGap, 1e-4f)
    }

    @Test
    fun `reset returns to empty and clears degraded`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 123, annotatedCount = 5))
        h.dispatch(ReadsealEvent.Reset)
        assertEquals(ReadsealStage.Empty, h.stage)
        assertTrue(h.state.dots.isEmpty())
        assertEquals(12f, h.state.sealGap, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline is all zero`() {
        val h = ReadsealHost()
        h.dispatch(ReadsealEvent.DataReady(chapters = 6, annotatedCount = 1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["markedCount"])
        val emptySnap = ReadsealStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
