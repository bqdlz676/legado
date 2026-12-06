package io.legado.app.core.reading.pagecache.cache

import io.legado.app.core.reading.pagecache.key.PageKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cache 子包单测（纯 JVM，只用 org.junit）：LRU 淘汰与命中刷新、邻页加权保留、
 * 三档预算保底、命中率统计与空样本不除零。
 */
class PageCacheTest {

    private fun key(chapter: Int, page: Int) = PageKey.of(chapter, page)

    @Test
    fun `放入后取回命中`() {
        val cache = PageCache(1000)
        cache.put(key(0, 0), 100, nowMs = 1)
        val entry = cache.get(key(0, 0), nowMs = 2)
        assertEquals(key(0, 0), entry?.key)
        assertEquals(100, entry?.byteSize)
    }

    @Test
    fun `命中刷新最后访问时刻`() {
        val cache = PageCache(1000)
        cache.put(key(0, 0), 100, nowMs = 1)
        val refreshed = cache.get(key(0, 0), nowMs = 99)
        assertEquals(99, refreshed?.lastAccessMs)
    }

    @Test
    fun `未命中记 miss 返 null`() {
        val cache = PageCache(1000)
        assertNull(cache.get(key(0, 4), nowMs = 1))
        assertEquals(1, cache.missCount)
    }

    @Test
    fun `纯 LRU 超预算淘汰最旧`() {
        val cache = PageCache(200, PageCachePolicy.PureLru)
        cache.put(key(0, 0), 100, nowMs = 1)
        cache.put(key(0, 1), 100, nowMs = 2)
        val evicted = cache.put(key(0, 2), 100, nowMs = 3)
        assertEquals(listOf(key(0, 0)), evicted)
        assertNull(cache.get(key(0, 0), nowMs = 4))
        assertTrue(cache.get(key(0, 1), nowMs = 4) != null)
    }

    @Test
    fun `命中刷新后旧条目不再先淘汰`() {
        val cache = PageCache(200, PageCachePolicy.PureLru)
        cache.put(key(0, 0), 100, nowMs = 1)
        cache.put(key(0, 1), 100, nowMs = 2)
        cache.get(key(0, 0), nowMs = 3) // 刷新 0 为最近使用
        val evicted = cache.put(key(0, 2), 100, nowMs = 4)
        assertEquals(listOf(key(0, 1)), evicted)
        assertTrue(cache.get(key(0, 0), nowMs = 5) != null)
    }

    @Test
    fun `单页超预算保底保留一页`() {
        val cache = PageCache(100, PageCachePolicy.PureLru)
        cache.put(key(0, 0), 80, nowMs = 1)
        val evicted = cache.put(key(0, 1), 200, nowMs = 2)
        assertEquals(listOf(key(0, 0)), evicted)
        assertEquals(1, cache.size)
        assertTrue(cache.get(key(0, 1), nowMs = 3) != null)
    }

    @Test
    fun `非法键不入缓存`() {
        val cache = PageCache(1000)
        val evicted = cache.put(PageKey.Invalid, 100, nowMs = 1)
        assertTrue(evicted.isEmpty())
        assertEquals(0, cache.size)
    }

    @Test
    fun `命中率按命中加未命中计`() {
        val cache = PageCache(1000)
        cache.put(key(0, 0), 100, nowMs = 1)
        cache.get(key(0, 0), nowMs = 2)
        cache.get(key(0, 1), nowMs = 2)
        cache.get(key(0, 0), nowMs = 2)
        assertEquals(2, cache.hitCount)
        assertEquals(1, cache.missCount)
        assertEquals(2.0 / 3.0, cache.hitRate(), 1e-9)
    }

    @Test
    fun `空样本命中率返 0 不除零`() {
        val cache = PageCache(1000)
        assertEquals(0.0, cache.hitRate(), 1e-9)
    }

    @Test
    fun `邻页加权保护当前页邻页`() {
        val cache = PageCache(200, PageCachePolicy.NeighborWeighted, neighborRadius = 1)
        val current = key(0, 5)
        cache.put(key(0, 5), 100, nowMs = 1, current) // 邻页（当前页本身）
        cache.put(key(0, 0), 100, nowMs = 2, current) // 非邻旧页
        val evicted = cache.put(key(0, 9), 100, nowMs = 3, current)
        assertEquals(listOf(key(0, 0)), evicted)
        assertTrue(cache.get(key(0, 5), nowMs = 4) != null)
        assertNull(cache.get(key(0, 0), nowMs = 4))
    }

    @Test
    fun `纯 LRU 不护邻页旧条目`() {
        val cache = PageCache(200, PageCachePolicy.PureLru, neighborRadius = 1)
        val current = key(0, 5)
        cache.put(key(0, 5), 100, nowMs = 1, current)
        cache.put(key(0, 0), 100, nowMs = 2, current)
        val evicted = cache.put(key(0, 9), 100, nowMs = 3, current)
        assertEquals(listOf(key(0, 5)), evicted)
        assertNull(cache.get(key(0, 5), nowMs = 4))
    }

    @Test
    fun `预算三档基础字节数`() {
        assertEquals(256L * 1024, CacheBudget.forTier(CacheBudget.LOW, 0))
        assertEquals(512L * 1024, CacheBudget.forTier(CacheBudget.MEDIUM, 0))
        assertEquals(1024L * 1024, CacheBudget.forTier(CacheBudget.HIGH, 0))
    }

    @Test
    fun `预算小于单页保底抬到单页大小`() {
        val budget = CacheBudget.forTier(CacheBudget.LOW, 512L * 1024)
        assertEquals(512L * 1024, budget)
    }

    @Test
    fun `页大小非正不抬档`() {
        assertEquals(256L * 1024, CacheBudget.forTier(CacheBudget.LOW, -10))
        assertEquals(256L * 1024, CacheBudget.forTier(CacheBudget.LOW, 0))
    }

    @Test
    fun `设备内存分档边界`() {
        assertEquals(CacheBudget.LOW, CacheBudget.classifyMb(100))
        assertEquals(CacheBudget.MEDIUM, CacheBudget.classifyMb(256))
        assertEquals(CacheBudget.HIGH, CacheBudget.classifyMb(512))
        assertEquals(CacheBudget.LOW, CacheBudget.classifyMb(-5))
    }
}
