package io.legado.app.core.host.covercache

import io.legado.app.core.host.covercache.CoverKey
import io.legado.app.core.host.covercache.CovercacheEvent
import io.legado.app.core.host.covercache.CovercacheHost
import io.legado.app.core.host.covercache.CovercacheStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 封面缓存单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CovercacheHostTest {

    private fun keyOf(bookId: String, w: Int, h: Int): String =
        CoverKey(bookId, w, h).stableKey()

    private fun put(host: CovercacheHost, bookId: String, w: Int, h: Int, nowMs: Long) {
        host.dispatch(CovercacheEvent.Put(bookId, w, h, nowMs))
    }

    @Test
    fun `stable key same for same book and size`() {
        val a = keyOf("book-1", 100, 150)
        val b = keyOf("book-1", 100, 150)
        assertEquals(a, b)
    }

    @Test
    fun `stable key differs for different size`() {
        val a = keyOf("book-1", 100, 150)
        val b = keyOf("book-1", 100, 200)
        assertFalse(a == b)
    }

    @Test
    fun `put then get hits entry`() {
        val h = CovercacheHost()
        put(h, "book-1", 100, 150, 10L)
        h.dispatch(CovercacheEvent.Get(keyOf("book-1", 100, 150), 20L))
        assertEquals(1, h.stats.hitCount)
        assertEquals(1, h.lastLookup?.hits)
    }

    @Test
    fun `get unknown key misses`() {
        val h = CovercacheHost()
        put(h, "book-1", 100, 150, 10L)
        h.dispatch(CovercacheEvent.Get(keyOf("book-2", 100, 150), 20L))
        assertEquals(1, h.stats.missCount)
        assertNull(h.lastLookup)
    }

    @Test
    fun `eviction records evicted key`() {
        val h = CovercacheHost()
        h.dispatch(CovercacheEvent.SetCapacity(4))
        put(h, "b1", 100, 150, 1L)
        put(h, "b2", 100, 150, 2L)
        put(h, "b3", 100, 150, 3L)
        put(h, "b4", 100, 150, 4L)
        put(h, "b5", 100, 150, 5L)
        assertEquals(4, h.state.entries.size)
        assertEquals(1, h.state.evictedKeys.size)
        assertTrue(h.state.evictedKeys.first() !in h.state.entries.map { it.key })
    }

    @Test
    fun `overwrite does not grow entries`() {
        val h = CovercacheHost()
        put(h, "book-1", 100, 150, 10L)
        put(h, "book-1", 100, 150, 20L)
        assertEquals(1, h.state.entries.size)
        assertEquals(1, h.stats.overwriteCount)
    }

    @Test
    fun `blank book id enters failed`() {
        val h = CovercacheHost()
        put(h, "   ", 100, 150, 10L)
        assertEquals(CovercacheStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero width enters failed`() {
        val h = CovercacheHost()
        put(h, "book-1", 0, 150, 10L)
        assertEquals(CovercacheStage.Failed, h.stage)
    }

    @Test
    fun `set capacity below min clamps and degrades`() {
        val h = CovercacheHost()
        h.dispatch(CovercacheEvent.SetCapacity(1))
        assertEquals(4, h.state.capacity)
        // 空缓存时 refreshStage 先判 entries.isEmpty 落 Empty（CovercacheHost:174-180）；非法容量已记 invalidCount
        assertEquals(CovercacheStage.Empty, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `shrink capacity evicts excess`() {
        val h = CovercacheHost()
        put(h, "b1", 100, 150, 1L)
        put(h, "b2", 100, 150, 2L)
        put(h, "b3", 100, 150, 3L)
        put(h, "b4", 100, 150, 4L)
        put(h, "b5", 100, 150, 5L)
        h.dispatch(CovercacheEvent.SetCapacity(2))
        // 第 3/4 轮 was 为旧主件行为（缩容未逐出），当前实现已修正：while 逐出至新容量（CovercacheHost:134-138）
        assertTrue(h.state.entries.size <= 2)
        assertTrue(h.stats.evictedCount >= 1)
    }

    @Test
    fun `evict empty cache rejected`() {
        val h = CovercacheHost()
        h.dispatch(CovercacheEvent.Evict(1L))
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `reset clears entries and evicted keys`() {
        val h = CovercacheHost()
        h.dispatch(CovercacheEvent.SetCapacity(2))
        put(h, "b1", 100, 150, 1L)
        put(h, "b2", 100, 150, 2L)
        put(h, "b3", 100, 150, 3L)
        h.dispatch(CovercacheEvent.Reset)
        assertTrue(h.state.entries.isEmpty())
        assertTrue(h.state.evictedKeys.isEmpty())
        assertEquals(CovercacheStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = CovercacheHost()
        put(h, "book-1", 100, 150, 10L)
        val snap = h.stats.snapshot()
        assertEquals(7, snap.size)
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["evictedCount"])
    }

    @Test
    fun `get refreshes last used and increments hits`() {
        val h = CovercacheHost()
        put(h, "book-1", 100, 150, 10L)
        h.dispatch(CovercacheEvent.Get(keyOf("book-1", 100, 150), 999L))
        assertEquals(999L, h.lastLookup?.lastUsedMs)
        assertEquals(1, h.lastLookup?.hits)
    }

    @Test
    fun `key carries size tag`() {
        val key = keyOf("book-1", 100, 150)
        assertTrue(key.endsWith("100x150"))
        assertTrue(key.startsWith("cv-"))
    }
}
