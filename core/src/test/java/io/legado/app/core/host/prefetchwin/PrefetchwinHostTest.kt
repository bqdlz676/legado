package io.legado.app.core.host.prefetchwin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预取窗口纯 JVM 单测：逐条对照判据，断言均为具体值——改坏行为即变红。 */
class PrefetchwinHostTest {

    private fun resolve(center: Int, total: Int, direction: WinDirection = WinDirection.Both): PrefetchwinHost {
        val h = PrefetchwinHost()
        h.dispatch(WinEvent.Resolve(center, total, direction, 1000L))
        return h
    }

    @Test
    fun `both direction resolves ordered window`() {
        val h = resolve(5, 20)
        assertEquals(listOf(6, 4, 7, 3), h.state.chapters)
        assertEquals(2, h.state.prevCount)
        assertEquals(2, h.state.nextCount)
        assertEquals(WinStage.Ready, h.stage)
    }

    @Test
    fun `forward direction keeps only next arm`() {
        val h = resolve(5, 20, WinDirection.Forward)
        assertEquals(listOf(6, 7), h.state.chapters)
        assertEquals(0, h.state.prevCount)
        assertEquals(2, h.state.nextCount)
    }

    @Test
    fun `backward direction keeps only prev arm`() {
        val h = resolve(5, 20, WinDirection.Backward)
        assertEquals(listOf(4, 3), h.state.chapters)
        assertEquals(2, h.state.prevCount)
        assertEquals(0, h.state.nextCount)
    }

    @Test
    fun `lower bound drops negative candidates`() {
        val h = resolve(0, 20)
        assertEquals(listOf(1, 2), h.state.chapters)
        assertEquals(0, h.state.prevCount)
        assertEquals(2, h.state.nextCount)
    }

    @Test
    fun `upper bound drops overflow candidates`() {
        val h = resolve(19, 20)
        assertEquals(listOf(18, 17), h.state.chapters)
        assertEquals(2, h.state.prevCount)
        assertEquals(0, h.state.nextCount)
    }

    @Test
    fun `negative center is clamped to zero and degrades`() {
        val h = resolve(-1, 20)
        assertEquals(0, h.state.center)
        assertTrue(h.state.clamped)
        assertEquals(WinStage.Degraded, h.stage)
        assertEquals(WinMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `overflow center is clamped to last chapter`() {
        val h = resolve(20, 20)
        assertEquals(19, h.state.center)
        assertTrue(h.state.clamped)
        assertEquals(WinStage.Degraded, h.stage)
    }

    @Test
    fun `single chapter book yields empty window`() {
        val h = resolve(0, 1)
        assertTrue(h.state.chapters.isEmpty())
        assertEquals(WinStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `zero chapter count enters failed`() {
        val h = PrefetchwinHost()
        h.dispatch(WinEvent.Resolve(0, 0, WinDirection.Both, 1000L))
        assertEquals(WinStage.Failed, h.stage)
        assertEquals(WinMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative chapter count enters failed`() {
        val h = PrefetchwinHost()
        h.dispatch(WinEvent.Resolve(2, -3, WinDirection.Both, 1000L))
        assertEquals(WinStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `reset returns to empty`() {
        val h = resolve(5, 20)
        h.dispatch(WinEvent.Reset)
        assertEquals(WinStage.Empty, h.stage)
        assertEquals(-1, h.state.center)
        assertTrue(h.state.chapters.isEmpty())
    }

    @Test
    fun `fresh host starts empty`() {
        val h = PrefetchwinHost()
        assertEquals(WinStage.Empty, h.stage)
        assertEquals(0, h.state.prevCount)
        assertEquals(0, h.state.nextCount)
    }

    @Test
    fun `default arm does not expand beyond two per side`() {
        val h = resolve(50, 100)
        assertEquals(4, h.state.chapters.size)
        assertEquals(listOf(51, 49, 52, 48), h.state.chapters)
    }

    @Test
    fun `reset keeps cumulative event stats`() {
        val h = resolve(5, 20)
        h.dispatch(WinEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.resolvedCount)
    }

    @Test
    fun `forward direction at upper bound keeps single next chapter`() {
        val h = resolve(18, 20, WinDirection.Forward)
        assertEquals(listOf(19), h.state.chapters)
        assertEquals(0, h.state.prevCount)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = resolve(5, 20)
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["resolvedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(h.state.reason.isNotEmpty())
    }
}
