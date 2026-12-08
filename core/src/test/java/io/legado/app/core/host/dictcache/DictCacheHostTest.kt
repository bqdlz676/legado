package io.legado.app.core.host.dictcache

import io.legado.app.core.host.dictcache.DictCacheEvent
import io.legado.app.core.host.dictcache.DictCacheHost
import io.legado.app.core.host.dictcache.DictCacheMark
import io.legado.app.core.host.dictcache.DictCacheStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 词典缓存 LRU 状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DictCacheHostTest {

    private fun host() = DictCacheHost()

    @Test
    fun `initial empty with default capacity eight`() {
        val h = host()
        assertEquals(0, h.state.entries.size)
        assertEquals(8, h.state.capacity)
        assertEquals(0, h.state.hitCount)
        assertEquals(0, h.state.missCount)
        assertEquals(DictCacheStage.Empty, h.stage)
    }

    @Test
    fun `get miss returns null and counts miss`() {
        val h = host()
        h.dispatch(DictCacheEvent.Get("none", 100L))
        assertNull(h.lastLookup)
        assertEquals(1, h.state.missCount)
        assertEquals(0, h.state.hitCount)
    }

    @Test
    fun `get hit increments hits and hitCount and refreshes time`() {
        val h = host()
        h.dispatch(DictCacheEvent.Put("fire", "焰", 10L))
        h.dispatch(DictCacheEvent.Get("fire", 90L))
        assertEquals(1, h.lastLookup?.hits)
        assertEquals(90L, h.lastLookup?.lastUsedMs)
        assertEquals(1, h.state.hitCount)
        assertEquals(0, h.state.missCount)
    }

    @Test
    fun `repeat put same word overwrites payload without new entry`() {
        val h = host()
        h.dispatch(DictCacheEvent.Put("fire", "焰", 10L))
        h.dispatch(DictCacheEvent.Put("fire", "火焰", 20L))
        assertEquals(1, h.state.entries.size)
        assertEquals("火焰", h.state.entries.first().payload)
        assertEquals(1, h.stats.overwriteCount)
        assertEquals(DictCacheMark.OVERWRITE, h.lastMark)
    }

    @Test
    fun `put beyond capacity evicts one and keeps invariant`() {
        val h = host()
        for (i in 1..9) {
            h.dispatch(DictCacheEvent.Put("w$i", "p$i", i.toLong()))
        }
        assertEquals(8, h.state.entries.size)
        assertTrue(h.state.entries.size <= h.state.capacity)
        assertEquals(1, h.stats.evictedCount)
    }

    @Test
    fun `eviction prefers fewer hits then older used time`() {
        val h = host()
        for (i in 1..8) {
            h.dispatch(DictCacheEvent.Put("w$i", "p$i", i.toLong()))
        }
        // w2 多命中一次，其余同刻；逐出时 w1（命中 0、最早）应先出局。
        h.dispatch(DictCacheEvent.Get("w2", 9L))
        h.dispatch(DictCacheEvent.Put("w9", "p9", 10L))
        val words = h.state.entries.map { it.word }.toSet()
        assertTrue("w1 应被逐出", "w1" !in words)
        assertTrue("w2 应保留", "w2" in words)
        assertEquals(8, h.state.entries.size)
    }

    @Test
    fun `capacity below eight falls back eight and counts invalid`() {
        val h = host()
        h.dispatch(DictCacheEvent.SetCapacity(3))
        assertEquals(8, h.state.capacity)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(DictCacheMark.INVALID, h.lastMark)
        // 空缓存优先于降级标记：entries 为空先落 Empty（DictCacheHost:179-181）
        assertEquals(DictCacheStage.Empty, h.stage)
    }

    @Test
    fun `capacity below min keeps eight and does not drop entries`() {
        val h = host()
        for (i in 1..8) {
            h.dispatch(DictCacheEvent.Put("w$i", "p$i", i.toLong()))
        }
        h.dispatch(DictCacheEvent.SetCapacity(4))
        assertEquals(8, h.state.capacity)
        assertEquals(8, h.state.entries.size)
        assertTrue(h.state.entries.size <= h.state.capacity)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `get refreshes last used so lru order moves`() {
        val h = host()
        h.dispatch(DictCacheEvent.Put("a", "甲", 10L))
        h.dispatch(DictCacheEvent.Put("b", "乙", 20L))
        h.dispatch(DictCacheEvent.Get("a", 100L))
        h.dispatch(DictCacheEvent.Evict(101L))
        val words = h.state.entries.map { it.word }.toSet()
        assertTrue("b 更旧应被逐出", "b" !in words)
        assertTrue("a 刚被访问应保留", "a" in words)
    }

    @Test
    fun `evict on empty cache rejected`() {
        val h = host()
        h.dispatch(DictCacheEvent.Evict(1L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(DictCacheMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.entries.size)
    }

    @Test
    fun `evict nonempty removes one and counts evicted`() {
        val h = host()
        h.dispatch(DictCacheEvent.Put("a", "甲", 10L))
        h.dispatch(DictCacheEvent.Put("b", "乙", 20L))
        h.dispatch(DictCacheEvent.Evict(21L))
        assertEquals(1, h.state.entries.size)
        assertEquals(1, h.stats.evictedCount)
        assertEquals(DictCacheMark.EVICTED, h.lastMark)
    }

    @Test
    fun `reset clears entries and counters`() {
        val h = host()
        h.dispatch(DictCacheEvent.Put("a", "甲", 10L))
        h.dispatch(DictCacheEvent.Get("a", 20L))
        h.dispatch(DictCacheEvent.Reset)
        assertEquals(0, h.state.entries.size)
        assertEquals(0, h.state.hitCount)
        assertEquals(0, h.state.missCount)
        assertEquals(8, h.state.capacity)
        assertEquals(DictCacheStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero clamped and finished`() {
        val h = host()
        h.dispatch(DictCacheEvent.Put("a", "甲", 10L))
        val snap = h.stats.snapshot()
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["finishedCount"])
        assertTrue(snap.containsKey("evictedCount"))
        assertTrue(snap.containsKey("overwriteCount"))
    }

    @Test
    fun `invariant holds through mixed sequence`() {
        val h = host()
        h.dispatch(DictCacheEvent.Put("a", "甲", 1L))
        h.dispatch(DictCacheEvent.Get("a", 2L))
        h.dispatch(DictCacheEvent.Put("b", "乙", 3L))
        h.dispatch(DictCacheEvent.SetCapacity(2))
        h.dispatch(DictCacheEvent.Put("c", "丙", 4L))
        h.dispatch(DictCacheEvent.Get("zz", 5L))
        assertTrue(h.state.entries.size <= h.state.capacity)
        assertTrue(h.state.capacity >= 8)
    }

    @Test
    fun `capacity above min is accepted`() {
        val h = host()
        h.dispatch(DictCacheEvent.SetCapacity(12))
        assertEquals(12, h.state.capacity)
        assertEquals(0, h.stats.invalidCount)
        assertEquals(DictCacheMark.PLAIN, h.lastMark)
    }

    @Test
    fun `event total counts every dispatch`() {
        val h = host()
        h.dispatch(DictCacheEvent.Get("none", 1L))
        h.dispatch(DictCacheEvent.Put("a", "甲", 2L))
        h.dispatch(DictCacheEvent.Evict(3L))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `reset retains accumulated event stats`() {
        val h = host()
        h.dispatch(DictCacheEvent.Put("a", "甲", 10L))
        h.dispatch(DictCacheEvent.Get("a", 20L))
        h.dispatch(DictCacheEvent.Reset)
        // Reset 本身也计入事件总数（dispatch:66），Put+Get+Reset 合计 3
        assertEquals(3, h.stats.eventTotal)
        assertEquals(0, h.stats.evictedCount)
        assertEquals(0, h.stats.overwriteCount)
    }
}
