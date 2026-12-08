package io.legado.app.core.host.warmqueue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预热队列纯 JVM 单测：逐条对照判据，断言均为具体值——改坏行为即变红。 */
class WarmqueueHostTest {

    private fun dispatch(
        pending: List<Int>,
        completed: List<Int> = emptyList(),
        concurrency: Int = WARMQUEUE_DEFAULT_CONCURRENCY,
    ): WarmqueueHost {
        val h = WarmqueueHost()
        h.dispatch(WarmqueueEvent.Dispatch(pending, completed, concurrency, 2000L))
        return h
    }

    @Test
    fun `normal dispatch splits first batch by concurrency`() {
        val h = dispatch(listOf(1, 2, 3, 4))
        assertEquals(listOf(1, 2), h.state.batch)
        assertEquals(2, h.state.remaining)
        assertFalse(h.state.idle)
        assertEquals(WarmqueueStage.Ready, h.stage)
        assertEquals(WarmqueueMark.PLAIN, h.lastMark)
    }

    @Test
    fun `completed chapters are removed from pending`() {
        val h = dispatch(listOf(1, 2, 3), completed = listOf(2))
        assertEquals(listOf(1, 3), h.state.pending)
        // 剔除 completed=2 后 unique=[1,3] 共 2 条；默认并发=2（Model:65），batch 发满 [1,3]，remaining=2−2=0（主件 71）。
        assertEquals(listOf(1, 3), h.state.batch)
        assertEquals(0, h.state.remaining)
    }

    @Test
    fun `concurrency above list length issues whole list`() {
        val h = dispatch(listOf(1, 2), concurrency = 3)
        assertEquals(listOf(1, 2), h.state.batch)
        assertEquals(0, h.state.remaining)
        assertFalse(h.state.idle)
    }

    @Test
    fun `empty pending drains to empty stage`() {
        val h = dispatch(emptyList())
        assertTrue(h.state.batch.isEmpty())
        assertTrue(h.state.idle)
        assertEquals(WarmqueueStage.Empty, h.stage)
        assertEquals(WarmqueueMark.EMPTY, h.lastMark)
        assertEquals(1, h.stats.drainedCount)
    }

    @Test
    fun `zero concurrency enters failed`() {
        val h = WarmqueueHost()
        h.dispatch(WarmqueueEvent.Dispatch(listOf(1), emptyList(), 0, 2000L))
        assertEquals(WarmqueueStage.Failed, h.stage)
        assertEquals(WarmqueueMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative concurrency enters failed`() {
        val h = WarmqueueHost()
        h.dispatch(WarmqueueEvent.Dispatch(listOf(1), emptyList(), -2, 2000L))
        assertEquals(WarmqueueStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `concurrency over max is clipped and degrades`() {
        val h = dispatch(listOf(1, 2, 3, 4, 5, 6), concurrency = 9)
        assertEquals(WARMQUEUE_MAX_CONCURRENCY, h.state.concurrency)
        assertEquals(listOf(1, 2, 3, 4), h.state.batch)
        assertEquals(2, h.state.remaining)
        assertEquals(WarmqueueStage.Degraded, h.stage)
        assertEquals(WarmqueueMark.CLIPPED, h.lastMark)
        assertEquals(1, h.stats.clippedCount)
    }

    @Test
    fun `duplicate pending chapters are deduped with count recorded`() {
        val h = dispatch(listOf(1, 1, 2))
        assertEquals(listOf(1, 2), h.state.pending)
        assertEquals(1, h.state.batch.size)
        assertEquals(WarmqueueStage.Degraded, h.stage)
        assertEquals(WarmqueueMark.DEDUP, h.lastMark)
        assertEquals(1, h.stats.dedupCount)
    }

    @Test
    fun `completed duplicates are tolerated`() {
        val h = dispatch(listOf(1, 2, 3), completed = listOf(2, 2))
        assertEquals(listOf(1, 3), h.state.pending)
        assertEquals(0, h.stats.dedupCount)
    }

    @Test
    fun `all completed pending drains to idle`() {
        val h = dispatch(listOf(1, 2), completed = listOf(1, 2))
        assertTrue(h.state.idle)
        assertEquals(WarmqueueStage.Empty, h.stage)
        assertTrue(h.state.batch.isEmpty())
    }

    @Test
    fun `reset returns to empty`() {
        val h = dispatch(listOf(1, 2, 3, 4))
        h.dispatch(WarmqueueEvent.Reset)
        assertEquals(WarmqueueStage.Empty, h.stage)
        assertTrue(h.state.idle)
        assertTrue(h.state.batch.isEmpty())
    }

    @Test
    fun `fresh host starts empty and idle`() {
        val h = WarmqueueHost()
        assertEquals(WarmqueueStage.Empty, h.stage)
        assertTrue(h.state.idle)
        assertEquals(0, h.state.concurrency)
    }

    @Test
    fun `remaining equals pending minus batch`() {
        val h = dispatch(listOf(1, 2, 3, 4, 5, 6), concurrency = 2)
        assertEquals(4, h.state.remaining)
        assertEquals(h.state.pending.size - h.state.batch.size, h.state.remaining)
        assertEquals(2, h.stats.issuedCount)
    }

    @Test
    fun `completed entry absent from pending is ignored`() {
        val h = dispatch(listOf(1, 2), completed = listOf(9))
        assertEquals(listOf(1, 2), h.state.pending)
        // 并发 2 发满两条，remaining=2−2=0（主件 71）；completed=9 不在 pending 被忽略。
        assertEquals(0, h.state.remaining)
    }

    @Test
    fun `injected nowMs is recorded without system clock`() {
        val h = WarmqueueHost()
        h.dispatch(WarmqueueEvent.Dispatch(listOf(1), emptyList(), 2, 7777L))
        assertEquals(7777L, h.lastNowMs)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = dispatch(listOf(1, 2, 3))
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(1, snap["dispatchedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(h.state.reason.isNotEmpty())
    }
}
