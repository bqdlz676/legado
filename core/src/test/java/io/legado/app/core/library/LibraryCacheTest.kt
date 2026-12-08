package io.legado.app.core.library

import io.legado.app.core.library.cache.CachePolicy
import io.legado.app.core.library.cache.CacheStats
import io.legado.app.core.library.cache.LruCache
import io.legado.app.core.library.cache.SchemaVersion
import io.legado.app.core.library.cache.migratePlan
import io.legado.app.core.library.cache.needsMigration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * cache 包单测（纯 JVM，只用 org.junit，禁 kotlin.test）。
 *
 * 断言回源生产件 KDoc 口径：LRU 淘汰最久未用、命中计数 Long、hitRate 不出 NaN、
 * policy 三阈值与时钟倒挂兜底、统计单体归并、迁移计划仅主版本升级且为纯字符串步骤。
 */
class LibraryCacheTest {

    // ---------- LruCache ----------

    @Test
    fun `容量满时淘汰最久未用条目`() {
        // 红点：淘汰队尾（最近使用）或无序淘汰，b 被误留。
        val cache = LruCache<String, String>(2)
        cache.put("a", "A")
        cache.put("b", "B")
        cache.put("c", "C")
        // accessOrder 队首为最久未用：put c 超容量先淘汰队首 a（LruCache:52-54），b、c 留队。
        assertNull(cache.get("a"))
        assertEquals("B", cache.get("b"))
        assertTrue(cache.get("c") == "C")
    }

    @Test
    fun `命中访问刷新热度后该条不被淘汰`() {
        // 红点：get 不重排访问序，刚读过的 a 会被当成最久未用丢掉。
        val cache = LruCache<String, String>(2)
        cache.put("a", "A")
        cache.put("b", "B")
        cache.get("a")
        cache.put("c", "C")
        assertEquals("A", cache.get("a"))
        assertNull(cache.get("b"))
    }

    @Test
    fun `命中与未命中分别计数`() {
        // 红点：计数错位或用 Int 长跑溢出，hits/misses 对不上访问次数。
        val cache = LruCache<String, String>(2)
        cache.put("a", "A")
        cache.get("a")
        cache.get("missing")
        assertEquals(1L, cache.hits)
        assertEquals(1L, cache.misses)
    }

    @Test
    fun `remove 移除条目并返回旧值`() {
        val cache = LruCache<String, String>(2)
        cache.put("a", "A")
        assertEquals("A", cache.remove("a"))
        assertNull(cache.remove("a"))
        assertEquals(0, cache.size)
    }

    @Test
    fun `size 随写入与淘汰回到容量内`() {
        val cache = LruCache<String, String>(2)
        cache.put("a", "A")
        cache.put("b", "B")
        cache.put("c", "C")
        assertEquals(2, cache.size)
    }

    @Test
    fun `覆盖写更新已有键的值`() {
        val cache = LruCache<String, String>(2)
        cache.put("a", "old")
        cache.put("a", "new")
        assertEquals("new", cache.get("a"))
    }

    @Test
    fun `容量构造非法值抛异常`() {
        // 红点：容量 0 或负数被静默接受，缓存边界无从定义。
        var thrown = false
        try {
            LruCache<String, String>(0)
        } catch (e: IllegalArgumentException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    // ---------- CacheStats ----------

    @Test
    fun `全零统计命中率返回一不出 NaN`() {
        // 红点：0/0 直接除，浮点得 NaN 污染上层展示。
        assertEquals(1f, CacheStats.ZERO.hitRate(), 0f)
    }

    @Test
    fun `未命中为零时命中率返回一`() {
        assertEquals(1f, CacheStats(5, 0, 2).hitRate(), 0f)
    }

    @Test
    fun `常规命中率按命中比计算`() {
        assertEquals(0.75f, CacheStats(3, 1, 0).hitRate(), 1e-6f)
    }

    @Test
    fun `统计单体 merge 三分量相加且不改入参`() {
        val a = CacheStats(1, 2, 3)
        val b = CacheStats(4, 5, 6)
        assertEquals(CacheStats(5, 7, 9), a.merge(b))
        assertEquals(CacheStats(1, 2, 3), a)
        assertEquals(CacheStats(4, 5, 6), b)
    }

    // ---------- CachePolicy ----------

    private fun policy() = CachePolicy(maxEntries = 3, ttlMs = 1000L, maxBytes = 1000L)

    @Test
    fun `条目数超上限不准入`() {
        assertFalse(policy().allowed(entries = 4, bytes = 0, nowMs = 0L, lastWriteMs = 0L))
    }

    @Test
    fun `字节数超上限不准入`() {
        assertFalse(policy().allowed(entries = 1, bytes = 1001L, nowMs = 0L, lastWriteMs = 0L))
    }

    @Test
    fun `存活超过 ttl 不准入`() {
        assertFalse(policy().allowed(entries = 1, bytes = 0L, nowMs = 1001L, lastWriteMs = 0L))
    }

    @Test
    fun `三条阈值全部守住准入`() {
        assertTrue(policy().allowed(entries = 3, bytes = 1000L, nowMs = 500L, lastWriteMs = 0L))
    }

    @Test
    fun `时钟倒挂负龄不判过期`() {
        // 红点：now 早于 lastWrite 时负龄被当成超长龄误杀热缓存。
        assertTrue(policy().allowed(entries = 1, bytes = 100L, nowMs = -100L, lastWriteMs = 0L))
    }

    // ---------- VersionMigration ----------

    @Test
    fun `主版本升级判定需要迁移`() {
        assertTrue(needsMigration(SchemaVersion(1, 0), SchemaVersion(2, 0)))
    }

    @Test
    fun `同主版本次版本变动不需要迁移`() {
        assertFalse(needsMigration(SchemaVersion(1, 0), SchemaVersion(1, 9)))
    }

    @Test
    fun `主版本回退不规划迁移`() {
        assertFalse(needsMigration(SchemaVersion(2, 0), SchemaVersion(1, 9)))
    }

    @Test
    fun `升级计划返回有序四步纯字符串`() {
        val plan = migratePlan(SchemaVersion(1, 0), SchemaVersion(2, 3))
        assertEquals(4, plan.size)
        assertTrue(plan.first().contains("快照可读"))
        assertTrue(plan[1].contains("1 → 2"))
        assertTrue(plan.last().contains("2.3"))
    }

    @Test
    fun `不迁移时计划为空清单`() {
        assertTrue(migratePlan(SchemaVersion(1, 0), SchemaVersion(1, 5)).isEmpty())
    }
}
