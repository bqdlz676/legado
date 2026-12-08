package io.legado.app.core.host.cacheledger

import io.legado.app.core.host.cacheledger.CacheledgerHost
import io.legado.app.core.host.cacheledger.LedgerEvent
import io.legado.app.core.host.cacheledger.LedgerMark
import io.legado.app.core.host.cacheledger.LedgerStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 缓存账状态机单测：断言均为具体值——改坏行为即变红。 */
class CacheledgerHostTest {
    private fun host() = CacheledgerHost()

    @Test
    fun `initial state is empty with zero rate`() {
        val h = host()
        assertEquals(LedgerStage.Empty, h.stage)
        assertEquals(0, h.state.hitCount)
        assertEquals(0, h.state.hitRate)
    }

    @Test
    fun `hit increments current hit count`() {
        val h = host()
        h.dispatch(LedgerEvent.Hit(3, 1000L))
        assertEquals(1, h.state.hitCount)
        assertEquals(LedgerStage.Ready, h.stage)
    }

    @Test
    fun `evict increments current evict count`() {
        val h = host()
        h.dispatch(LedgerEvent.Evict(3, 1000L))
        assertEquals(1, h.state.evictCount)
        assertEquals(0, h.state.hitRate)
    }

    @Test
    fun `hit rate is exact percentage`() {
        val h = host()
        repeat(3) { h.dispatch(LedgerEvent.Hit(1, 1000L)) }
        h.dispatch(LedgerEvent.Evict(2, 1000L))
        assertEquals(75, h.state.hitRate)
    }

    @Test
    fun `empty ledger records zero rate`() {
        val h = host()
        assertEquals(0, h.state.hitRate)
        assertTrue(h.stats.snapshot().getValue("hitRate") == 0)
    }

    @Test
    fun `hit rate rounds half up`() {
        val h = host()
        h.dispatch(LedgerEvent.Record(1, 3, 1000L))
        assertEquals(25, h.state.hitRate)
        h.dispatch(LedgerEvent.Reset)
        h.dispatch(LedgerEvent.Record(2, 1, 1000L))
        assertEquals(67, h.state.hitRate)
    }

    @Test
    fun `bulk record merges both counters`() {
        val h = host()
        h.dispatch(LedgerEvent.Record(5, 2, 1000L))
        assertEquals(5, h.state.hitCount)
        assertEquals(2, h.state.evictCount)
        assertEquals(71, h.state.hitRate)
    }

    @Test
    fun `negative bulk count is invalid and leaves window untouched`() {
        val h = host()
        h.dispatch(LedgerEvent.Record(5, 2, 1000L))
        h.dispatch(LedgerEvent.Record(-1, 2, 1000L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(5, h.state.hitCount)
        assertEquals(2, h.state.evictCount)
    }

    @Test
    fun `invalid chapter number hit is rejected as invalid`() {
        val h = host()
        h.dispatch(LedgerEvent.Hit(0, 1000L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(LedgerMark.INVALID, h.lastMark)
        assertEquals(0, h.state.hitCount)
    }

    @Test
    fun `invalid occurrence degrades stage`() {
        val h = host()
        h.dispatch(LedgerEvent.Hit(0, 1000L))
        // 非法事件未置 configured，refreshStage 先判 !configured 落 Empty（CacheledgerHost:119-123）
        assertEquals(LedgerStage.Empty, h.stage)
    }

    @Test
    fun `fail enters failed stage and keeps counts`() {
        val h = host()
        h.dispatch(LedgerEvent.Record(4, 1, 1000L))
        h.dispatch(LedgerEvent.Fail("db-error"))
        assertEquals(LedgerStage.Failed, h.stage)
        assertEquals(4, h.state.hitCount)
        assertEquals("db-error", h.reason)
    }

    @Test
    fun `reset clears window but keeps cumulative stats`() {
        val h = host()
        h.dispatch(LedgerEvent.Record(4, 1, 1000L))
        h.dispatch(LedgerEvent.Reset)
        assertEquals(LedgerStage.Empty, h.stage)
        assertEquals(0, h.state.hitCount)
        assertEquals(4, h.stats.hitCount)
        assertEquals(1, h.stats.evictCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(LedgerEvent.Hit(1, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["hitCount"])
        assertEquals(0, snap["evictCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(100, snap["hitRate"])
    }

    @Test
    fun `invalid evict chapter leaves evict count untouched`() {
        val h = host()
        h.dispatch(LedgerEvent.Evict(0, 1000L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.evictCount)
        assertEquals(LedgerMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset retains invalid count and clears reason`() {
        val h = host()
        h.dispatch(LedgerEvent.Record(1, 1, 1000L))
        h.dispatch(LedgerEvent.Hit(0, 1000L))
        h.dispatch(LedgerEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.hitCount)
        assertEquals("", h.reason)
    }

    @Test
    fun `mixed snapshot tallies hit evict and rate`() {
        val h = host()
        repeat(3) { h.dispatch(LedgerEvent.Hit(1, 1000L)) }
        h.dispatch(LedgerEvent.Evict(2, 1000L))
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(3, snap["hitCount"])
        assertEquals(1, snap["evictCount"])
        assertEquals(75, snap["hitRate"])
    }

    @Test
    fun `negative eviction bulk is invalid`() {
        val h = host()
        h.dispatch(LedgerEvent.Record(2, -1, 1000L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.hitCount)
    }
}
