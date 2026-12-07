package io.legado.app.core.host.warmwin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预热窗口纯 JVM 单测：逐条对照判据，断言均为具体值——改坏行为即变红。 */
class WarmwinHostTest {

    private fun resolve(current: Int, total: Int, front: Int = 2, back: Int = 2): WarmwinHost {
        val h = WarmwinHost()
        h.dispatch(WarmwinEvent.Resolve(current, total, front, back, 1000L))
        return h
    }

    @Test
    fun `both arms resolve ordered window`() {
        val h = resolve(5, 20)
        assertEquals(listOf(6, 7, 4, 3), h.state.chapters)
        assertEquals(2, h.state.front)
        assertEquals(2, h.state.back)
        assertEquals(WarmwinStage.Ready, h.stage)
        assertEquals(WarmwinMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero front keeps only back arm`() {
        val h = resolve(5, 20, front = 0, back = 2)
        assertEquals(listOf(6, 7), h.state.chapters)
    }

    @Test
    fun `zero back keeps only front arm`() {
        val h = resolve(5, 20, front = 2, back = 0)
        assertEquals(listOf(4, 3), h.state.chapters)
    }

    @Test
    fun `lower bound drops negative candidates`() {
        val h = resolve(0, 20)
        assertEquals(listOf(1, 2), h.state.chapters)
    }

    @Test
    fun `upper bound drops overflow candidates`() {
        val h = resolve(19, 20)
        assertEquals(listOf(18, 17), h.state.chapters)
    }

    @Test
    fun `negative current is clamped to zero and degrades`() {
        val h = resolve(-1, 20)
        assertEquals(0, h.state.current)
        assertTrue(h.state.clamped)
        assertEquals(WarmwinStage.Degraded, h.stage)
        assertEquals(WarmwinMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overflow current is clamped to last chapter`() {
        val h = resolve(20, 20)
        assertEquals(19, h.state.current)
        assertTrue(h.state.clamped)
        assertEquals(WarmwinStage.Degraded, h.stage)
    }

    @Test
    fun `single chapter book yields empty window`() {
        val h = resolve(0, 1)
        assertTrue(h.state.chapters.isEmpty())
        assertEquals(WarmwinStage.Empty, h.stage)
        assertEquals(WarmwinMark.EMPTY, h.lastMark)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero chapter count enters failed`() {
        val h = WarmwinHost()
        h.dispatch(WarmwinEvent.Resolve(0, 0, 2, 2, 1000L))
        assertEquals(WarmwinStage.Failed, h.stage)
        assertEquals(WarmwinMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative chapter count enters failed`() {
        val h = WarmwinHost()
        h.dispatch(WarmwinEvent.Resolve(2, -3, 2, 2, 1000L))
        assertEquals(WarmwinStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative front arm enters failed`() {
        val h = WarmwinHost()
        h.dispatch(WarmwinEvent.Resolve(2, 20, -1, 2, 1000L))
        assertEquals(WarmwinStage.Failed, h.stage)
        assertEquals(WarmwinMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative back arm enters failed`() {
        val h = WarmwinHost()
        h.dispatch(WarmwinEvent.Resolve(2, 20, 2, -2, 1000L))
        assertEquals(WarmwinStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `oversized arm is clipped to max and degrades`() {
        val h = resolve(50, 100, front = 20, back = 20)
        assertEquals(WarmwinStage.Degraded, h.stage)
        assertEquals(WarmwinMark.CLIPPED, h.lastMark)
        assertEquals(WARMWIN_MAX_ARM * 2, h.state.chapters.size)
        assertEquals(1, h.stats.clippedCount)
    }

    @Test
    fun `duplicate candidates are removed with count recorded`() {
        val h = resolve(1, 3, front = 5, back = 5)
        assertEquals(listOf(2, 0), h.state.chapters)
        assertEquals(8, h.state.duplicates)
        assertEquals(8, h.stats.dedupCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = resolve(5, 20)
        h.dispatch(WarmwinEvent.Reset)
        assertEquals(WarmwinStage.Empty, h.stage)
        assertEquals(-1, h.state.current)
        assertTrue(h.state.chapters.isEmpty())
    }

    @Test
    fun `fresh host starts empty`() {
        val h = WarmwinHost()
        assertEquals(WarmwinStage.Empty, h.stage)
        assertEquals(0, h.state.front)
        assertEquals(0, h.state.back)
        assertFalse(h.state.clamped)
    }

    @Test
    fun `reset keeps cumulative event stats`() {
        val h = resolve(5, 20)
        h.dispatch(WarmwinEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.resolvedCount)
    }

    @Test
    fun `injected nowMs is recorded without system clock`() {
        val h = WarmwinHost()
        h.dispatch(WarmwinEvent.Resolve(5, 20, 2, 2, 4242L))
        assertEquals(4242L, h.lastNowMs)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = resolve(5, 20)
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(1, snap["resolvedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(h.state.reason.isNotEmpty())
    }

    @Test
    fun `middle chapter keeps both sides intact`() {
        val h = resolve(10, 30, front = 3, back = 3)
        assertEquals(listOf(11, 12, 13, 9, 8, 7), h.state.chapters)
        assertEquals(6, h.state.chapters.size)
        assertEquals(WarmwinStage.Ready, h.stage)
    }
}
