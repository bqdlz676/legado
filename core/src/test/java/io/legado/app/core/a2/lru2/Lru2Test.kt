package io.legado.app.core.a2.lru2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lru2 三件（Replacement2 / EvictOrder2 / LruStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：命中提序、未命中入队；LRU 汰队首，2Q 先汰 A1 再汰 Am；
 * 淘汰序按 lastSeq 升序、hits 升序、key 升序兜底；容量 ≤0 钳 1 标 CLAMPED；空白键 INVALID 不入队；
 * 命中率 = 命中 / (命中+未命中)；快照三态分桶对账。
 */
class Lru2Test {

    // —— 正例：LRU 访问序与淘汰 ——

    /** 正例：访问 A,B,C 后回访 A，淘汰序 B,C,A（A 最新居尾）。 */
    @Test
    fun lruHitReordersToTail() {
        val cache = Replacement2(capacity = 3)
        cache.access("A"); cache.access("B"); cache.access("C")
        cache.access("A")
        assertEquals(listOf("B", "C", "A"), cache.evictOrder())
    }

    /** 正例：容量 2，入账 A,B,C 时挤出最久未访问的 A。 */
    @Test
    fun lruEvictsLeastRecent() {
        val cache = Replacement2(capacity = 2)
        cache.put("A"); cache.put("B")
        assertEquals("A", cache.put("C"))
        assertEquals(listOf("B", "C"), cache.evictOrder())
    }

    /** 正例：重复访问同键命中累计；两次命中一次未命中，快照计数对账。 */
    @Test
    fun accessHitIncrementsHits() {
        val cache = Replacement2(capacity = 3)
        cache.access("X")
        cache.access("X")
        val snap = cache.snapshot()
        // 依 KDoc（hitCount=命中次数、missCount=未命中次数）：首次未命中、二次命中，1/1。
        assertEquals(1, snap.hitCount)
        assertEquals(1, snap.missCount)
        assertEquals(2, cache.records().first().hits)
    }

    /** 正例：2Q 首次进入的键归新入队 A1。 */
    @Test
    fun twoQNewEntryGoesToA1() {
        val cache = Replacement2(capacity = 3, policy = Policy2.TWO_Q)
        cache.access("A")
        assertEquals(Queue2.A1, cache.records().first().queue)
    }

    /** 正例：2Q 再次访问的键从 A1 提升到热队 Am。 */
    @Test
    fun twoQRevisitPromotesToAm() {
        val cache = Replacement2(capacity = 3, policy = Policy2.TWO_Q)
        cache.access("A")
        cache.access("A")
        assertEquals(Queue2.AM, cache.records().first().queue)
    }

    /** 正例：命中率 = 命中 / 请求；A,B,A 两次命中一次未命中，比率 2/3。 */
    @Test
    fun hitRateComputed() {
        val cache = Replacement2(capacity = 3)
        cache.access("A"); cache.access("B"); cache.access("A")
        val snap = cache.snapshot()
        assertEquals(3, snap.accessCount)
        assertEquals(2, snap.hitCount)
        assertEquals(2.0 / 3.0, snap.hitRate, 1e-9)
    }

    /** 正例：淘汰顺序可复现，两次排序结果一致。 */
    @Test
    fun evictOrderReproducible() {
        val cache = Replacement2(capacity = 3)
        cache.access("A"); cache.access("B"); cache.access("C")
        assertEquals(cache.evictOrder(), cache.evictOrder())
    }

    /** 正例：同序号先按命中少在前；命中再相同按键名升序兜底。 */
    @Test
    fun evictOrderTieBreakByHitsThenKey() {
        val records = listOf(
            EntryRecord2("b", hits = 2, lastSeq = 10, queue = Queue2.AM),
            EntryRecord2("a", hits = 1, lastSeq = 10, queue = Queue2.AM),
        )
        assertEquals(listOf("a", "b"), EvictOrder2.order(records))

        val sameHits = listOf(
            EntryRecord2("b", hits = 1, lastSeq = 10, queue = Queue2.AM),
            EntryRecord2("a", hits = 1, lastSeq = 10, queue = Queue2.AM),
        )
        assertEquals(listOf("a", "b"), EvictOrder2.order(sameHits))
    }

    /** 正例：put 挤出时返回被淘汰键；前两次入账不挤出。 */
    @Test
    fun putReturnsEvictedKey() {
        val cache = Replacement2(capacity = 2)
        assertNull(cache.put("A"))
        assertNull(cache.put("B"))
        assertEquals("A", cache.put("C"))
    }

    /** 正例：缩容到 1，保留最新访问键，其余按序淘汰。 */
    @Test
    fun resizeRetainsNewest() {
        val cache = Replacement2(capacity = 3)
        cache.access("A"); cache.access("B"); cache.access("C")
        cache.access("A")
        val outcome = cache.resize(1)
        assertEquals(listOf("A"), outcome.retained)
        assertEquals(listOf("B", "C"), outcome.evicted)
        assertEquals(Policy2.LRU, outcome.policy)
    }

    // —— 边界：容量钳制与空缓存 ——

    /** 边界：容量 ≤0 钳为 1，不崩；第二条入账挤出第一条，快照标 CLAMPED。 */
    @Test
    fun capacityZeroClamped() {
        val cache = Replacement2(capacity = 0)
        cache.access("A")
        cache.access("B")
        assertEquals(1, cache.size())
        val snap = cache.snapshot()
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.evictCount)
    }

    /** 边界：缩容负值钳为 1，回执标 CLAMPED，保留一条。 */
    @Test
    fun resizeNegativeClamped() {
        val cache = Replacement2(capacity = 3)
        cache.access("A"); cache.access("B"); cache.access("C")
        val outcome = cache.resize(-5)
        assertEquals(Mark2.CLAMPED, outcome.mark)
        assertEquals(1, outcome.retained.size)
        assertEquals(2, outcome.evicted.size)
    }

    /** 边界：空缓存快照计数全 0，空基线标 ASSUMED 口径。 */
    @Test
    fun emptyCacheSnapshot() {
        val cache = Replacement2(capacity = 3)
        val snap = cache.snapshot()
        assertEquals(0, snap.accessCount)
        assertEquals(0, snap.evictCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0.0, snap.hitRate, 0.0)
    }

    /** 边界：缩容挤出顺序与当前淘汰序前缀一致。 */
    @Test
    fun resizeEvictsInOrder() {
        val cache = Replacement2(capacity = 3)
        cache.access("A"); cache.access("B"); cache.access("C")
        val orderBefore = cache.evictOrder()
        val outcome = cache.resize(1)
        assertEquals(orderBefore.dropLast(1), outcome.evicted)
    }

    // —— 非法收口 + 快照对账 ——

    /** 非法收口：空 / 纯空白键返 INVALID 不入队；快照 invalid 分桶对账。 */
    @Test
    fun blankKeyInvalidAndSnapshot() {
        val cache = Replacement2(capacity = 3)
        assertEquals(Mark2.INVALID, cache.access(""))
        assertEquals(Mark2.INVALID, cache.access("  "))
        assertEquals(0, cache.size())
        assertNull(cache.put(""))

        val recorder = LruStats2Recorder()
        recorder.recordAccess(false, Mark2.INVALID)
        recorder.recordAccess(false, Mark2.INVALID)
        recorder.recordResize(Mark2.PLAIN)
        val snap = recorder.snapshot()
        assertEquals(2, snap.invalidCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(1, snap.resizeCount)
        assertEquals(LruStats2.Empty.evictCount, 0)
    }
}
