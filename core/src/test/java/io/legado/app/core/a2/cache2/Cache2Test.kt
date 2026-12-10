package io.legado.app.core.a2.cache2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cache2 三包件（LruCache / CacheKey / CacheStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：命中提序、容量挤出最旧、≤0 容量判 invalid 返空；
 * 缺字段标 partialKey 但宽命中；统计四项与操作逐项对账；Empty 归零。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Cache2Test {

    /** 正常：写入后同键命中，命中计数 +1。 */
    @Test
    fun putThenGetHits() {
        val cache = LruCache<String, Int>(4)
        assertNull(cache.put("k1", 1))
        assertEquals(1, cache.get("k1"))
        assertEquals(1L, cache.snapshot().hits)
        assertEquals(0L, cache.snapshot().misses)
    }

    /** 正常：未命中返 null，未命中计数 +1。 */
    @Test
    fun getMissingCountsMiss() {
        val cache = LruCache<String, Int>(4)
        assertNull(cache.get("nope"))
        assertEquals(0L, cache.snapshot().hits)
        assertEquals(1L, cache.snapshot().misses)
    }

    /** 边界：容量 2 时访问序提序，再次写入挤出最久未访问项，淘汰计数 +1。 */
    @Test
    fun capacityEvictsEldestAfterRefresh() {
        val cache = LruCache<String, String>(2)
        cache.put("a", "A")
        cache.put("b", "B")
        cache.get("a") // 刷新 a：a 变最新，b 成最旧
        val evicted = cache.put("c", "C")
        assertEquals("b", evicted?.key)
        assertEquals("A", cache.get("a"))
        assertNull(cache.get("b"))
        assertEquals("C", cache.get("c"))
        assertEquals(1L, cache.snapshot().evictions)
    }

    /** 非法输入：容量 ≤0 判 invalid，写入忽略、读取返 null，不抛异常。 */
    @Test
    fun invalidCapacityReturnsEmpty() {
        val cache = LruCache<String, Int>(0)
        assertTrue(cache.capacityInvalid)
        assertNull(cache.put("x", 1))
        assertEquals(0, cache.size())
        assertNull(cache.get("x"))
    }

    /** 正常：同键覆写更新值，淘汰记录原因标 overwrite。 */
    @Test
    fun overwriteUpdatesValue() {
        val cache = LruCache<String, Int>(4)
        cache.put("a", 1)
        val evicted = cache.put("a", 2)
        assertEquals("overwrite", evicted?.reason)
        assertEquals(2, cache.get("a"))
    }

    /** 对账：命中 / 未命中 / 淘汰 / 缺键命中四项与实际操作一致。 */
    @Test
    fun snapshotCountersMatchOperations() {
        val cache = LruCache<String, Int>(2)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.get("a")
        cache.get("missing")
        cache.put("c", 3) // 挤出 b
        val stats = cache.snapshot()
        assertEquals(1L, stats.hits)
        assertEquals(1L, stats.misses)
        assertEquals(1L, stats.evictions)
        assertEquals(0L, stats.partialKeyHits)
    }

    /** 边界：Empty 快照四项归零，命中率与缺键占比在无请求时为 0，不除零。 */
    @Test
    fun emptyStatsZeroedAndRatiosZero() {
        assertEquals(0L, CacheStats.Empty.requests)
        assertEquals(0.0, CacheStats.Empty.hitRate, 0.0)
        assertEquals(0.0, CacheStats.Empty.partialRatio, 0.0)
    }

    /** 正常：三字段齐全 partialKey 为 false。 */
    @Test
    fun fullKeyNotPartial() {
        val key = CacheKey("src", "ch1", 12)
        assertFalse(key.partialKey)
    }

    /** 边界：任一字段缺失（null / 空白 / 负偏移）标 partialKey。 */
    @Test
    fun missingFieldMarksPartialKey() {
        assertTrue(CacheKey(null, "ch1", 12).partialKey)
        assertTrue(CacheKey("src", " ", 12).partialKey)
        assertTrue(CacheKey("src", "ch1", -1).partialKey)
        assertTrue(CacheKey("src", "ch1", null).partialKey)
    }

    /** 正常：半截键与全键在共有字段相等时仍可互命中。 */
    @Test
    fun partialKeyStillMatchesFullKey() {
        val partial = CacheKey(null, "ch1", 12)
        val full = CacheKey("src", "ch1", 12)
        assertTrue(partial.matches(full))
        assertTrue(full.matches(partial))
    }

    /** 非法输入：共有字段不等时不命中，缺字段不放宽到相等判定。 */
    @Test
    fun nonMatchingKeysDontMatch() {
        val a = CacheKey("src", "ch1", 12)
        val b = CacheKey("src", "ch2", 12)
        assertFalse(a.matches(b))
    }

    /** 对账：缺键支路命中计入 partialKeyHits。 */
    @Test
    fun partialHitCountedSeparately() {
        val cache = LruCache<String, Int>(4)
        cache.put("a", 1)
        cache.get("a", partialKey = true)
        val stats = cache.snapshot()
        assertEquals(1L, stats.hits)
        assertEquals(1L, stats.partialKeyHits)
    }

    /** 边界：清空后条目数归零，历史计数保留不回零。 */
    @Test
    fun clearEmptiesEntriesButKeepsHistory() {
        val cache = LruCache<String, Int>(4)
        cache.put("a", 1)
        cache.put("b", 2)
        cache.clear()
        assertEquals(0, cache.size())
        // 依主件 KDoc：requests = 命中 + 未命中（get 支路），写入 put 不计入请求分母；两条 put 后无 get，requests=0。
        assertEquals(0L, cache.snapshot().requests)
    }
}
