package io.legado.app.core.host.chapterprefetch

import io.legado.app.core.host.chapterprefetch.ChapterPrefetchHost
import io.legado.app.core.host.chapterprefetch.PrefetchEvent
import io.legado.app.core.host.chapterprefetch.PrefetchStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节预取状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChapterPrefetchHostTest {

    private fun hostAt(center: Int = 5, count: Int = 20): ChapterPrefetchHost {
        val h = ChapterPrefetchHost()
        h.dispatch(PrefetchEvent.SetCenter(center, count))
        return h
    }

    @Test
    fun `set center enqueues ordered window`() {
        val h = hostAt(5, 20)
        assertEquals(listOf(7, 3), h.state.queued)
        assertEquals(2, h.state.inflight)
        assertEquals(PrefetchStage.Ready, h.stage)
    }

    @Test
    fun `priority order is next one prev one next two prev two`() {
        val h = hostAt(10, 30)
        assertEquals(listOf(12, 8), h.state.queued)
        assertEquals(2, h.state.inflight)
    }

    @Test
    fun `lower bound drops out of range candidates`() {
        val h = hostAt(0, 20)
        // 候选 1、2 合法；MAX_INFLIGHT=2 两条都入在飞，队列为空（ChapterPrefetchHost:176/:192-196）
        assertEquals(emptyList<Int>(), h.state.queued)
        assertEquals(2, h.state.inflight)
    }

    @Test
    fun `upper bound drops out of range candidates`() {
        val h = hostAt(19, 20)
        // 候选 18、17 合法；MAX_INFLIGHT=2 两条都入在飞，队列为空（ChapterPrefetchHost:176/:192-196）
        assertEquals(emptyList<Int>(), h.state.queued)
        assertEquals(2, h.state.inflight)
    }

    @Test
    fun `inflight capped at two`() {
        val h = hostAt(5, 20)
        assertEquals(2, h.state.inflight)
        assertEquals(listOf(7, 3), h.state.queued)
    }

    @Test
    fun `loaded frees slot and pulls next from queue`() {
        val h = hostAt(5, 20)
        h.dispatch(PrefetchEvent.Loaded(6))
        assertTrue(h.state.loaded.contains(6))
        assertEquals(2, h.state.inflight)
        assertEquals(listOf(3), h.state.queued)
    }

    @Test
    fun `loaded chapter is not requeued on rebuild`() {
        val h = hostAt(5, 20)
        h.dispatch(PrefetchEvent.Loaded(6))
        val before = h.stats.dedupedCount
        h.dispatch(PrefetchEvent.SetCenter(5, 20))
        assertEquals(before + 1, h.stats.dedupedCount)
        assertFalse(h.state.queued.contains(6))
    }

    @Test
    fun `two failures keep chapter retryable and degrade`() {
        val h = hostAt(5, 20)
        h.dispatch(PrefetchEvent.Failed(6))
        h.dispatch(PrefetchEvent.Failed(6))
        assertEquals(2, h.state.failCount[6])
        assertEquals(PrefetchStage.Degraded, h.stage)
        assertTrue(h.state.queued.contains(6))
    }

    @Test
    fun `third failure skips chapter permanently`() {
        val h = hostAt(5, 20)
        repeat(3) { h.dispatch(PrefetchEvent.Failed(6)) }
        assertEquals(1, h.stats.skippedCount)
        assertFalse(h.state.failCount.containsKey(6))
        h.dispatch(PrefetchEvent.SetCenter(5, 20))
        assertFalse(h.state.queued.contains(6))
    }

    @Test
    fun `next advances center and rebuilds window`() {
        val h = hostAt(5, 20)
        h.dispatch(PrefetchEvent.Next)
        assertEquals(6, h.state.center)
        assertEquals(listOf(8, 4), h.state.queued)
    }

    @Test
    fun `prev advances center and rebuilds window`() {
        val h = hostAt(5, 20)
        h.dispatch(PrefetchEvent.Prev)
        assertEquals(4, h.state.center)
        assertEquals(listOf(6, 2), h.state.queued)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = ChapterPrefetchHost()
        assertEquals(PrefetchStage.Empty, h.stage)
        assertEquals(-1, h.state.center)
        assertTrue(h.state.queued.isEmpty())
    }

    @Test
    fun `reset returns to empty`() {
        val h = hostAt(5, 20)
        h.dispatch(PrefetchEvent.Reset)
        assertEquals(PrefetchStage.Empty, h.stage)
        assertTrue(h.state.queued.isEmpty())
        assertTrue(h.state.loaded.isEmpty())
        assertEquals(0, h.state.inflight)
    }

    @Test
    fun `invalid set center enters failed`() {
        val h = ChapterPrefetchHost()
        h.dispatch(PrefetchEvent.SetCenter(-1, 5))
        assertEquals(PrefetchStage.Failed, h.stage)
        h.dispatch(PrefetchEvent.SetCenter(2, 0))
        assertEquals(PrefetchStage.Failed, h.stage)
    }

    @Test
    fun `failed receipt for unknown chapter is rejected`() {
        val h = ChapterPrefetchHost()
        h.dispatch(PrefetchEvent.Failed(3))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `loaded receipt for unknown chapter is rejected`() {
        val h = hostAt(5, 20)
        h.dispatch(PrefetchEvent.Loaded(42))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = hostAt(5, 20)
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(0, snap["skippedCount"])
        assertEquals(0, snap["dedupedCount"])
    }
}
