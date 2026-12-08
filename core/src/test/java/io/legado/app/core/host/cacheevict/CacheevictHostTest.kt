package io.legado.app.core.host.cacheevict

import io.legado.app.core.host.cacheevict.CacheevictHost
import io.legado.app.core.host.cacheevict.EvictEntry
import io.legado.app.core.host.cacheevict.EvictEvent
import io.legado.app.core.host.cacheevict.EvictMark
import io.legado.app.core.host.cacheevict.EvictReadState
import io.legado.app.core.host.cacheevict.EvictStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 淘汰决策状态机单测：断言均为具体值——改坏行为即变红。 */
class CacheevictHostTest {
    private fun host() = CacheevictHost()
    private fun entry(no: Int, state: EvictReadState, used: Long, size: Long) =
        EvictEntry(no, state, used, size)

    @Test
    fun `initial state is empty with zero evicted`() {
        val h = host()
        assertEquals(EvictStage.Empty, h.stage)
        assertTrue(h.state.evicted.isEmpty())
        assertEquals(0L, h.state.survivorBytes)
    }

    @Test
    fun `snapshot valid entries lands ready with survivor bytes`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(listOf(entry(1, EvictReadState.READ, 100L, 30L)), 100L, 1000L))
        assertEquals(EvictStage.Ready, h.stage)
        assertEquals(30L, h.state.survivorBytes)
    }

    @Test
    fun `under capacity decides with empty evicted batch`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(listOf(entry(1, EvictReadState.READ, 100L, 30L)), 100L, 1000L))
        h.dispatch(EvictEvent.Decide(1000L))
        assertTrue(h.state.evicted.isEmpty())
        assertEquals(30L, h.state.survivorBytes)
        assertTrue(h.state.decided)
    }

    @Test
    fun `over capacity evicts unread before read and current`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(
            listOf(
                entry(3, EvictReadState.CURRENT, 100L, 10L),
                entry(2, EvictReadState.READ, 90L, 10L),
                entry(1, EvictReadState.UNREAD, 80L, 10L),
            ), 20L, 1000L,
        ))
        h.dispatch(EvictEvent.Decide(1000L))
        assertEquals(listOf(1), h.state.evicted)
        assertEquals(20L, h.state.survivorBytes)
    }

    @Test
    fun `same state evicts least recently used first`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(
            listOf(
                entry(6, EvictReadState.UNREAD, 200L, 10L),
                entry(5, EvictReadState.UNREAD, 50L, 10L),
            ), 10L, 1000L,
        ))
        h.dispatch(EvictEvent.Decide(1000L))
        assertEquals(listOf(5), h.state.evicted)
    }

    @Test
    fun `read chapter evicted before current reading`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(
            listOf(
                entry(3, EvictReadState.CURRENT, 10L, 10L),
                entry(2, EvictReadState.READ, 100L, 10L),
            ), 10L, 1000L,
        ))
        h.dispatch(EvictEvent.Decide(1000L))
        assertEquals(listOf(2), h.state.evicted)
    }

    @Test
    fun `zero capacity evicts every chapter`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(
            listOf(entry(1, EvictReadState.READ, 10L, 10L), entry(2, EvictReadState.READ, 20L, 10L)),
            0L, 1000L,
        ))
        h.dispatch(EvictEvent.Decide(1000L))
        assertEquals(listOf(1, 2), h.state.evicted)
        assertEquals(0L, h.state.survivorBytes)
    }

    @Test
    fun `empty snapshot enters empty stage`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(emptyList(), 100L, 1000L))
        assertEquals(EvictStage.Empty, h.stage)
        assertEquals(EvictMark.EMPTY, h.lastMark)
    }

    @Test
    fun `negative capacity report is invalid and leaves state untouched`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(listOf(entry(1, EvictReadState.READ, 10L, 10L)), -1L, 1000L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(EvictMark.INVALID, h.lastMark)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `decide before snapshot is rejected`() {
        val h = host()
        h.dispatch(EvictEvent.Decide(1000L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(EvictMark.REJECTED, h.lastMark)
    }

    @Test
    fun `duplicate chapter and negative size are invalid and excluded`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(
            listOf(
                entry(1, EvictReadState.READ, 10L, 10L),
                entry(1, EvictReadState.READ, 20L, 10L),
                entry(2, EvictReadState.READ, 30L, -5L),
            ), 100L, 1000L,
        ))
        assertEquals(2, h.stats.invalidCount)
        assertEquals(1, h.state.entries.size)
        assertEquals(EvictStage.Degraded, h.stage)
    }

    @Test
    fun `fail keeps evicted batch and enters failed stage`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(listOf(entry(1, EvictReadState.UNREAD, 10L, 10L)), 0L, 1000L))
        h.dispatch(EvictEvent.Decide(1000L))
        h.dispatch(EvictEvent.Fail("io-error"))
        assertEquals(EvictStage.Failed, h.stage)
        assertEquals(listOf(1), h.state.evicted)
        assertEquals("io-error", h.reason)
    }

    @Test
    fun `reset clears state but keeps cumulative stats`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(listOf(entry(1, EvictReadState.READ, 10L, 10L)), 100L, 1000L))
        h.dispatch(EvictEvent.Reset)
        assertEquals(EvictStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(emptyList(), 100L, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["evictedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["emptyCount"])
    }

    @Test
    fun `future used entry is invalid and excluded`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(
            listOf(entry(1, EvictReadState.READ, 2000L, 10L)),
            100L, 1000L,
        ))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.entries.size)
    }

    @Test
    fun `decide on empty snapshot records empty count`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(emptyList(), 100L, 1000L))
        h.dispatch(EvictEvent.Decide(1000L))
        assertEquals(1, h.stats.emptyCount)
        assertTrue(h.state.evicted.isEmpty())
        assertEquals(0L, h.state.survivorBytes)
        assertTrue(h.state.decided)
    }

    @Test
    fun `reset retains event total and clears reason`() {
        val h = host()
        h.dispatch(EvictEvent.Snapshot(listOf(entry(1, EvictReadState.READ, 10L, 10L)), 100L, 1000L))
        h.dispatch(EvictEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0L, h.state.survivorBytes)
        assertEquals("", h.reason)
    }
}
