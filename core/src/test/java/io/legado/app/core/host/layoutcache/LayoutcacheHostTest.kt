package io.legado.app.core.host.layoutcache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分页缓存键纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class LayoutcacheHostTest {

    private fun host() = LayoutcacheHost()

    private fun define(h: LayoutcacheHost, capacity: Int = 2) {
        h.dispatch(CacheEvent.Define(capacity = capacity, nowMs = 0L))
    }

    @Test
    fun `initial state empty with zero counters`() {
        val h = host()
        assertEquals(0, h.state.entryCount)
        assertEquals(0, h.state.hitCount)
        assertEquals(0, h.state.missCount)
        assertEquals(CacheStage.Empty, h.stage)
    }

    @Test
    fun `define capacity lands ready and configured`() {
        val h = host()
        define(h)
        assertTrue(h.state.configured)
        assertEquals(2, h.state.capacity)
        assertEquals(CacheStage.Ready, h.stage)
    }

    @Test
    fun `touch new key misses and builds stable key`() {
        val h = host()
        define(h)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 1L))
        assertEquals(1, h.state.entryCount)
        assertEquals(CacheMark.MISS, h.lastMark)
        assertEquals("c0-f16-w360", h.state.entries[0].key)
        assertEquals(1, h.stats.missCount)
    }

    @Test
    fun `touch same key hits and keeps one entry`() {
        val h = host()
        define(h)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 1L))
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 2L))
        assertEquals(1, h.state.entryCount)
        assertEquals(CacheMark.HIT, h.lastMark)
        assertEquals(1, h.state.hitCount)
        assertEquals(1, h.stats.hitCount)
    }

    @Test
    fun `same params same key different width different key`() {
        val h = host()
        define(h, capacity = 4)
        h.dispatch(CacheEvent.Touch(chapter = 3, fontSize = 18, screenWidth = 360, nowMs = 1L))
        h.dispatch(CacheEvent.Touch(chapter = 3, fontSize = 18, screenWidth = 400, nowMs = 2L))
        assertEquals(2, h.state.entryCount)
        assertEquals("c3-f18-w360", h.state.entries[0].key)
        assertEquals("c3-f18-w400", h.state.entries[1].key)
    }

    @Test
    fun `lru evicts oldest when full`() {
        val h = host()
        define(h, capacity = 2)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 1L))
        h.dispatch(CacheEvent.Touch(chapter = 1, fontSize = 16, screenWidth = 360, nowMs = 2L))
        h.dispatch(CacheEvent.Touch(chapter = 2, fontSize = 16, screenWidth = 360, nowMs = 3L))
        assertEquals(2, h.state.entryCount)
        assertEquals(listOf("c0-f16-w360"), h.state.evictedKeys)
        assertEquals(CacheStage.Degraded, h.stage)
        assertEquals(1, h.stats.evictCount)
    }

    @Test
    fun `touch existing refreshes lru order`() {
        val h = host()
        define(h, capacity = 2)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 1L))
        h.dispatch(CacheEvent.Touch(chapter = 1, fontSize = 16, screenWidth = 360, nowMs = 2L))
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 3L))
        h.dispatch(CacheEvent.Touch(chapter = 2, fontSize = 16, screenWidth = 360, nowMs = 4L))
        assertEquals(2, h.state.entryCount)
        assertEquals(listOf("c1-f16-w360"), h.state.evictedKeys)
    }

    @Test
    fun `evict event removes oldest and records key`() {
        val h = host()
        define(h, capacity = 4)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 1L))
        h.dispatch(CacheEvent.Touch(chapter = 1, fontSize = 16, screenWidth = 360, nowMs = 2L))
        h.dispatch(CacheEvent.Evict(nowMs = 3L))
        assertEquals(1, h.state.entryCount)
        assertEquals(listOf("c0-f16-w360"), h.state.evictedKeys)
        assertEquals(CacheMark.EVICT, h.lastMark)
    }

    @Test
    fun `negative chapter fails and counts invalid`() {
        val h = host()
        define(h)
        h.dispatch(CacheEvent.Touch(chapter = -1, fontSize = 16, screenWidth = 360, nowMs = 4L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CacheMark.INVALID, h.lastMark)
        assertEquals(CacheStage.Failed, h.stage)
    }

    @Test
    fun `zero font size fails`() {
        val h = host()
        define(h)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 0, screenWidth = 360, nowMs = 5L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CacheStage.Failed, h.stage)
    }

    @Test
    fun `zero screen width fails`() {
        val h = host()
        define(h)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 0, nowMs = 6L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CacheStage.Failed, h.stage)
    }

    @Test
    fun `non positive capacity fails`() {
        val h = host()
        h.dispatch(CacheEvent.Define(capacity = 0, nowMs = 7L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CacheStage.Failed, h.stage)
    }

    @Test
    fun `touch before define stays off`() {
        val h = host()
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 8L))
        assertEquals(CacheMark.OFF, h.lastMark)
        assertEquals(CacheStage.Empty, h.stage)
        assertEquals(0, h.stats.touchCount)
    }

    @Test
    fun `reset clears entries and evicted keys`() {
        val h = host()
        define(h, capacity = 1)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 9L))
        h.dispatch(CacheEvent.Touch(chapter = 1, fontSize = 16, screenWidth = 360, nowMs = 10L))
        h.dispatch(CacheEvent.Reset)
        assertEquals(0, h.state.entryCount)
        assertEquals(0, h.state.evictedKeys.size)
        assertEquals(CacheStage.Empty, h.stage)
    }

    @Test
    fun `hit and miss counters accumulate across touches`() {
        val h = host()
        define(h, capacity = 4)
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 11L))
        h.dispatch(CacheEvent.Touch(chapter = 0, fontSize = 16, screenWidth = 360, nowMs = 12L))
        h.dispatch(CacheEvent.Touch(chapter = 1, fontSize = 16, screenWidth = 360, nowMs = 13L))
        assertEquals(1, h.state.hitCount)
        assertEquals(2, h.state.missCount)
        assertFalse(h.state.entries.isEmpty())
    }
}
