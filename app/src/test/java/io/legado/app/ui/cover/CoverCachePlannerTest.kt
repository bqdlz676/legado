package io.legado.app.ui.cover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CoverCachePlanner] 纯函数单测：逐 sealed 分支与六类边界推演容量闸、同键闸、条目脏数据闸、
 * 命中复用、过期失效、空缓存、LRU 淘汰序与确定性。纯 JVM，不引平台 / 视图类型；断言都打到
 * 结论类型、原因码、回带条目与淘汰清单，可失败。
 */
class CoverCachePlannerTest {

    private fun entry(
        key: String,
        expires: Boolean = false,
        expireAtMs: Long = 0L,
        accessCount: Int = 0,
        lastUsedMs: Long = 0L,
    ): CoverCacheEntry = CoverCacheEntry(
        key = key,
        expires = expires,
        expireAtMs = expireAtMs,
        accessCount = accessCount,
        lastUsedMs = lastUsedMs,
    )

    private fun plan(
        entries: List<CoverCacheEntry>,
        capacity: Int = 3,
        nowMs: Long = 1000L,
        key: String = "cover-a",
    ): CoverCacheDecision = CoverCachePlanner.plan(
        entries = entries,
        capacity = capacity,
        nowMs = nowMs,
        key = key,
    )

    private fun rejected(decision: CoverCacheDecision): CoverCacheDecision.Rejected =
        decision as CoverCacheDecision.Rejected

    private fun hit(decision: CoverCacheDecision): CoverCacheDecision.Hit =
        decision as CoverCacheDecision.Hit

    private fun miss(decision: CoverCacheDecision): CoverCacheDecision.Miss =
        decision as CoverCacheDecision.Miss

    private fun planEviction(decision: CoverCacheDecision): CoverCacheEviction.Plan =
        decision.evictionAsPlan()

    @Test
    fun `zero capacity rejects zero capacity`() {
        val decision = plan(entries = emptyList(), capacity = 0)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.ZERO_CAPACITY, rejected.reason)
        assertTrue(rejected.retainedEntries.isEmpty())
    }

    @Test
    fun `negative capacity rejects negative capacity`() {
        val decision = plan(entries = emptyList(), capacity = -2)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.NEGATIVE_CAPACITY, rejected.reason)
    }

    @Test
    fun `empty entries misses with no eviction`() {
        val decision = plan(entries = emptyList(), key = "cover-ghost")

        val miss = miss(decision)
        assertTrue(miss.eviction is CoverCacheEviction.None)
    }

    @Test
    fun `valid hit returns hit and echoes entry`() {
        val entries = listOf(entry(key = "cover-a", lastUsedMs = 5L))

        val decision = plan(entries = entries)

        val hit = hit(decision)
        assertEquals("cover-a", hit.entry.key)
        assertEquals(0, hit.entry.accessCount)
    }

    @Test
    fun `expired match does not hit and lists expired purge`() {
        val entries = listOf(
            entry(key = "cover-a", expires = true, expireAtMs = 500L, lastUsedMs = 5L),
        )

        val decision = plan(entries = entries)

        assertFalse(decision is CoverCacheDecision.Hit)
        val miss = miss(decision)
        val eviction = planEviction(miss)
        assertEquals(listOf("cover-a"), eviction.expiredKeys)
        assertTrue(eviction.lruVictimKeys.isEmpty())
    }

    @Test
    fun `missing expiry deadline zero rejects`() {
        val entries = listOf(entry(key = "cover-a", expires = true, expireAtMs = 0L))

        val decision = plan(entries = entries)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.MISSING_EXPIRY, rejected.reason)
    }

    @Test
    fun `missing expiry negative deadline rejects`() {
        val entries = listOf(entry(key = "cover-a", expires = true, expireAtMs = -5L))

        val decision = plan(entries = entries)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.MISSING_EXPIRY, rejected.reason)
    }

    @Test
    fun `duplicate key rejects duplicate key`() {
        val entries = listOf(
            entry(key = "cover-a", lastUsedMs = 1L),
            entry(key = "cover-a", lastUsedMs = 2L),
        )

        val decision = plan(entries = entries)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.DUPLICATE_KEY, rejected.reason)
        assertEquals(2, rejected.retainedEntries.size)
    }

    @Test
    fun `access count over cap rejects`() {
        val entries = listOf(
            entry(key = "cover-a", accessCount = CoverCacheLimits.MAX_ACCESS_COUNT + 1),
        )

        val decision = plan(entries = entries)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.ACCESS_COUNT_OVER_CAP, rejected.reason)
    }

    @Test
    fun `blank key rejects blank key`() {
        val entries = listOf(entry(key = "   "))

        val decision = plan(entries = entries)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.BLANK_KEY, rejected.reason)
    }

    @Test
    fun `negative access count rejects`() {
        val entries = listOf(entry(key = "cover-a", accessCount = -1))

        val decision = plan(entries = entries)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.NEGATIVE_ACCESS_COUNT, rejected.reason)
    }

    @Test
    fun `miss under free capacity needs no eviction`() {
        val entries = listOf(
            entry(key = "cover-a", lastUsedMs = 1L),
            entry(key = "cover-b", lastUsedMs = 2L),
        )

        val decision = plan(entries = entries, capacity = 3, key = "cover-ghost")

        val miss = miss(decision)
        assertTrue(miss.eviction is CoverCacheEviction.None)
    }

    @Test
    fun `at capacity admission evicts oldest lru victim`() {
        val entries = listOf(
            entry(key = "cover-a", lastUsedMs = 10L),
            entry(key = "cover-b", lastUsedMs = 20L),
        )

        val decision = plan(entries = entries, capacity = 2, key = "cover-ghost")

        val eviction = planEviction(miss(decision))
        assertEquals(listOf("cover-a"), eviction.lruVictimKeys)
        assertTrue(eviction.expiredKeys.isEmpty())
    }

    @Test
    fun `lru tie on last used breaks by key ascending`() {
        val entries = listOf(
            entry(key = "cover-b", lastUsedMs = 10L),
            entry(key = "cover-a", lastUsedMs = 10L),
        )

        val decision = plan(entries = entries, capacity = 2, key = "cover-ghost")

        val eviction = planEviction(miss(decision))
        assertEquals(listOf("cover-a"), eviction.lruVictimKeys)
    }

    @Test
    fun `expired entries and lru victims are listed separately`() {
        val entries = listOf(
            entry(key = "cover-a", expires = true, expireAtMs = 500L, lastUsedMs = 1L),
            entry(key = "cover-b", lastUsedMs = 10L),
            entry(key = "cover-c", lastUsedMs = 20L),
        )

        val decision = plan(entries = entries, capacity = 2, key = "cover-ghost")

        val eviction = planEviction(miss(decision))
        assertEquals(listOf("cover-a"), eviction.expiredKeys)
        assertEquals(listOf("cover-b"), eviction.lruVictimKeys)
    }

    @Test
    fun `forever entry never expires at late now`() {
        val entries = listOf(entry(key = "cover-a", expires = false, lastUsedMs = 1L))

        val decision = plan(entries = entries, nowMs = Long.MAX_VALUE)

        assertTrue(decision is CoverCacheDecision.Hit)
    }

    @Test
    fun `hit at exact deadline is expired`() {
        val entries = listOf(
            entry(key = "cover-a", expires = true, expireAtMs = 1000L, lastUsedMs = 1L),
        )

        val decision = plan(entries = entries, nowMs = 1000L)

        assertFalse(decision is CoverCacheDecision.Hit)
        assertTrue(decision is CoverCacheDecision.Miss)
    }

    @Test
    fun `future deadline entry hits`() {
        val entries = listOf(
            entry(key = "cover-a", expires = true, expireAtMs = 2000L, lastUsedMs = 1L),
        )

        val decision = plan(entries = entries, nowMs = 1000L)

        assertTrue(decision is CoverCacheDecision.Hit)
    }

    @Test
    fun `same input plans deterministically equal`() {
        val entries = listOf(
            entry(key = "cover-a", lastUsedMs = 1L),
            entry(key = "cover-b", expires = true, expireAtMs = 500L, lastUsedMs = 2L),
        )

        val first = plan(entries = entries, key = "cover-ghost")
        val second = plan(entries = entries, key = "cover-ghost")

        assertEquals(first, second)
    }

    @Test
    fun `rejection keeps retained entries original order`() {
        val entries = listOf(
            entry(key = "cover-b", accessCount = -3),
            entry(key = "cover-a", lastUsedMs = 1L),
        )

        val decision = plan(entries = entries)

        val rejected = rejected(decision)
        assertEquals(CoverCacheRejectReason.NEGATIVE_ACCESS_COUNT, rejected.reason)
        assertEquals("cover-b", rejected.retainedEntries[0].key)
        assertEquals("cover-a", rejected.retainedEntries[1].key)
    }

    @Test
    fun `oversized snapshot evicts enough lru victims`() {
        val entries = listOf(
            entry(key = "cover-a", lastUsedMs = 10L),
            entry(key = "cover-b", lastUsedMs = 20L),
            entry(key = "cover-c", lastUsedMs = 30L),
            entry(key = "cover-d", lastUsedMs = 40L),
        )

        val decision = plan(entries = entries, capacity = 2, key = "cover-ghost")

        val eviction = planEviction(miss(decision))
        assertEquals(listOf("cover-a", "cover-b", "cover-c"), eviction.lruVictimKeys)
    }

    @Test
    fun `hit carries reason and does not report eviction`() {
        val entries = listOf(entry(key = "cover-a", accessCount = 7, lastUsedMs = 3L))

        val decision = plan(entries = entries)

        val hit = hit(decision)
        assertEquals(7, hit.entry.accessCount)
        assertTrue(hit.reason.isNotBlank())
    }

    @Test
    fun `max access count boundary allowed`() {
        val entries = listOf(
            entry(key = "cover-a", accessCount = CoverCacheLimits.MAX_ACCESS_COUNT),
        )

        val decision = plan(entries = entries)

        assertTrue(decision is CoverCacheDecision.Hit)
    }

    @Test
    fun `absent key miss reason names requested key`() {
        val entries = listOf(entry(key = "cover-a", lastUsedMs = 1L))

        val decision = plan(entries = entries, key = "cover-missing")

        val miss = miss(decision)
        assertEquals("cover-missing", miss.requestedKey)
        assertTrue(miss.reason.contains("cover-missing"))
    }

    private fun CoverCacheDecision.evictionAsPlan(): CoverCacheEviction.Plan =
        when (this) {
            is CoverCacheDecision.Miss -> eviction as CoverCacheEviction.Plan
            else -> throw AssertionError("预期 Miss 结论，实际 $this")
        }
}
