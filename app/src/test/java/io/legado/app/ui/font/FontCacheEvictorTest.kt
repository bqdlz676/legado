package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字体缓存淘汰状态机单测（WB178）。
 *
 * 覆盖：未超容量不淘汰、超一字节淘汰一条、超量淘汰多条、次数少者先淘汰、次数相同按
 * 时间早者先淘汰、淘汰后总字节与释放字节正确、touch 计数递增 / 刷新时刻 / 同刻幂等、
 * 容量非正 / 键空 / 键重复 / 字节负 / 时间戳负 / 超项数上限六类拒绝、大样本抽样与
 * 跨输入排列确定序。纯 JVM 驱动 [FontCacheEvictor]，不依赖 Robolectric 与 Android 框架。
 */
class FontCacheEvictorTest {

    private companion object {
        const val CAP = 100L
        const val MAX_ITEMS = 12
    }

    private fun entry(
        key: String,
        bytes: Long,
        count: Int = 0,
        atMs: Long = 1000L,
    ) = FontCacheEntry(
        key = key,
        bytes = bytes,
        usageCount = count,
        lastUsedAtMs = atMs,
    )

    private fun rejected(state: FontCacheState) = state as FontCacheState.FontCacheRejected

    // ---------- 正常路径：未超容量 ----------

    @Test
    fun `idle when within capacity and item limit`() {
        val state = FontCacheEvictor.evict(
            listOf(entry("body", 30L * 1024), entry("title", 20L * 1024)),
            capacityBytes = 60L * 1024,
            maxItems = MAX_ITEMS,
        )

        assertTrue(state is FontCacheState.FontCacheIdle)
    }

    @Test
    fun `evict one entry when one byte over capacity`() {
        val state = FontCacheEvictor.evict(
            listOf(
                entry("a", 60, count = 5, atMs = 1000),
                entry("b", 41, count = 5, atMs = 1000),
            ),
            capacityBytes = CAP,
            maxItems = MAX_ITEMS,
        )

        assertTrue(state is FontCacheState.FontCacheAdvanced)
        val advanced = state as FontCacheState.FontCacheAdvanced
        assertEquals(listOf("a"), advanced.evictedKeys)
        assertEquals(41L, advanced.totalBytesAfter)
        assertEquals(60L, advanced.releasedBytes)
        assertEquals(1, advanced.itemCount)
    }

    @Test
    fun `evict multiple entries when far over capacity`() {
        val state = FontCacheEvictor.evict(
            listOf(
                entry("a", 60, atMs = 300),
                entry("b", 40, atMs = 200),
                entry("c", 30, atMs = 100),
            ),
            capacityBytes = 60,
            maxItems = MAX_ITEMS,
        )

        val advanced = state as FontCacheState.FontCacheAdvanced
        assertEquals(listOf("c", "b"), advanced.evictedKeys)
        assertEquals(60L, advanced.totalBytesAfter)
        assertEquals(70L, advanced.releasedBytes)
        assertEquals(1, advanced.itemCount)
    }

    // ---------- 双键排序口径 ----------

    @Test
    fun `lower usage count evicted first`() {
        val state = FontCacheEvictor.evict(
            listOf(
                entry("hot", 50, count = 10, atMs = 1000),
                entry("cold", 50, count = 1, atMs = 1000),
            ),
            capacityBytes = 60,
            maxItems = MAX_ITEMS,
        )

        val advanced = state as FontCacheState.FontCacheAdvanced
        assertEquals(listOf("cold"), advanced.evictedKeys)
        assertEquals(50L, advanced.totalBytesAfter)
    }

    @Test
    fun `same usage count earlier timestamp evicted first`() {
        val state = FontCacheEvictor.evict(
            listOf(
                entry("newer", 50, count = 5, atMs = 1000),
                entry("older", 50, count = 5, atMs = 500),
            ),
            capacityBytes = 60,
            maxItems = MAX_ITEMS,
        )

        val advanced = state as FontCacheState.FontCacheAdvanced
        assertEquals(listOf("older"), advanced.evictedKeys)
        assertEquals(50L, advanced.totalBytesAfter)
    }

    @Test
    fun `total bytes after eviction matches remaining sum`() {
        val state = FontCacheEvictor.evict(
            listOf(
                entry("a", 25, atMs = 300),
                entry("b", 25, atMs = 200),
                entry("c", 25, atMs = 100),
            ),
            capacityBytes = 50,
            maxItems = MAX_ITEMS,
        )

        val advanced = state as FontCacheState.FontCacheAdvanced
        assertEquals(50L, advanced.totalBytesAfter)
        assertEquals(25L, advanced.releasedBytes)
        assertEquals(listOf("c"), advanced.evictedKeys)
    }

    @Test
    fun `released bytes equal evicted entries sum`() {
        val state = FontCacheEvictor.evict(
            listOf(
                entry("x", 30, atMs = 300),
                entry("y", 20, atMs = 200),
                entry("z", 10, atMs = 100),
            ),
            // 淘汰 z(10)+y(20)=30 后留存 x=30，须落在容量内；容量取 30（原 25 会把 x 一并排出）。
            capacityBytes = 30,
            maxItems = MAX_ITEMS,
        )

        val advanced = state as FontCacheState.FontCacheAdvanced
        assertEquals(listOf("z", "y"), advanced.evictedKeys)
        assertEquals(30L, advanced.releasedBytes)
        assertEquals(30L, advanced.totalBytesAfter)
    }

    // ---------- touch 口径 ----------

    @Test
    fun `touch increments usage count`() {
        val result = FontCacheEvictor.touch(entry("body", 40, count = 0, atMs = 1000), atMs = 2000)

        assertTrue(result is FontCacheTouchResult.FontCacheTouched)
        val touched = result as FontCacheTouchResult.FontCacheTouched
        assertEquals(1, touched.entry.usageCount)
        assertEquals(2000L, touched.entry.lastUsedAtMs)
    }

    @Test
    fun `touch refreshes timestamp`() {
        val result = FontCacheEvictor.touch(entry("title", 40, count = 3, atMs = 1000), atMs = 2500)

        val touched = result as FontCacheTouchResult.FontCacheTouched
        assertEquals(4, touched.entry.usageCount)
        assertEquals(2500L, touched.entry.lastUsedAtMs)
    }

    @Test
    fun `touch at same moment is idempotent by default`() {
        val result = FontCacheEvictor.touch(entry("body", 40, count = 1, atMs = 1000), atMs = 1000)

        val touched = result as FontCacheTouchResult.FontCacheTouched
        assertEquals(1, touched.entry.usageCount)
        assertEquals(1000L, touched.entry.lastUsedAtMs)
    }

    @Test
    fun `touch idempotency disabled still increments at same moment`() {
        val result = FontCacheEvictor.touch(
            entry("body", 40, count = 1, atMs = 1000),
            atMs = 1000,
            idempotentSameMoment = false,
        )

        val touched = result as FontCacheTouchResult.FontCacheTouched
        assertEquals(2, touched.entry.usageCount)
    }

    // ---------- 拒绝分支：六类非法输入 ----------

    @Test
    fun `reject when capacity non positive`() {
        val zero = FontCacheEvictor.evict(listOf(entry("body", 10)), capacityBytes = 0, maxItems = MAX_ITEMS)
        val negative = FontCacheEvictor.evict(listOf(entry("body", 10)), capacityBytes = -1, maxItems = MAX_ITEMS)

        assertEquals(FontCacheRejectReason.CAPACITY_NON_POSITIVE, rejected(zero).reason)
        assertEquals(FontCacheRejectReason.CAPACITY_NON_POSITIVE, rejected(negative).reason)
    }

    @Test
    fun `reject when key blank`() {
        val state = FontCacheEvictor.evict(
            listOf(entry("   ", 10)),
            capacityBytes = CAP,
            maxItems = MAX_ITEMS,
        )

        val rejected = rejected(state)
        assertEquals(FontCacheRejectReason.EMPTY_KEY, rejected.reason)
        assertEquals("   ", rejected.offendingKey)
    }

    @Test
    fun `reject when duplicate key`() {
        val state = FontCacheEvictor.evict(
            listOf(entry("dup", 10), entry("dup", 20)),
            capacityBytes = CAP,
            maxItems = MAX_ITEMS,
        )

        val rejected = rejected(state)
        assertEquals(FontCacheRejectReason.DUPLICATE_KEY, rejected.reason)
        assertEquals("dup", rejected.offendingKey)
    }

    @Test
    fun `reject when bytes negative`() {
        val state = FontCacheEvictor.evict(
            listOf(entry("body", -5)),
            capacityBytes = CAP,
            maxItems = MAX_ITEMS,
        )

        val rejected = rejected(state)
        assertEquals(FontCacheRejectReason.NEGATIVE_BYTES, rejected.reason)
        assertEquals(-5L, rejected.offendingBytes)
    }

    @Test
    fun `reject when timestamp negative`() {
        val state = FontCacheEvictor.evict(
            listOf(entry("body", 10, atMs = -1)),
            capacityBytes = CAP,
            maxItems = MAX_ITEMS,
        )

        val rejected = rejected(state)
        assertEquals(FontCacheRejectReason.NEGATIVE_TIMESTAMP, rejected.reason)
        assertEquals("body", rejected.offendingKey)
    }

    @Test
    fun `reject when item count exceeds limit`() {
        val state = FontCacheEvictor.evict(
            listOf(entry("a", 10), entry("b", 10), entry("c", 10)),
            capacityBytes = CAP,
            maxItems = 2,
        )

        val rejected = rejected(state)
        assertEquals(FontCacheRejectReason.ITEM_LIMIT_EXCEEDED, rejected.reason)
        assertNull(rejected.offendingBytes)
    }

    // ---------- 确定性与大样本 ----------

    @Test
    fun `single oversized entry is evicted and leaves empty cache`() {
        val state = FontCacheEvictor.evict(
            listOf(entry("huge", 500)),
            capacityBytes = 100,
            maxItems = MAX_ITEMS,
        )

        val advanced = state as FontCacheState.FontCacheAdvanced
        assertEquals(listOf("huge"), advanced.evictedKeys)
        assertEquals(0, advanced.itemCount)
        assertEquals(0L, advanced.totalBytesAfter)
        assertEquals(500L, advanced.releasedBytes)
    }

    @Test
    fun `large sample sampled eviction matches deterministic expectation`() {
        val entries = (0 until 40).map { i ->
            entry(
                key = "f%02d".format(i),
                bytes = ((i % 7) + 1) * 10L,
                count = i % 5,
                atMs = 1000L + i,
            )
        }

        val forward = FontCacheEvictor.evict(entries, capacityBytes = 300, maxItems = 40)
        val reversed = FontCacheEvictor.evict(entries.reversed(), capacityBytes = 300, maxItems = 40)

        val a = forward as FontCacheState.FontCacheAdvanced
        val b = reversed as FontCacheState.FontCacheAdvanced
        assertEquals(a.evictedKeys, b.evictedKeys)
        assertEquals(a.totalBytesAfter, b.totalBytesAfter)
        assertEquals(a.releasedBytes, b.releasedBytes)
        assertTrue(a.evictedKeys.isNotEmpty())
    }

    @Test
    fun `eviction order stable across input permutations`() {
        val entries = listOf(
            entry("a", 30, count = 2, atMs = 300),
            entry("b", 30, count = 2, atMs = 200),
            entry("c", 30, count = 1, atMs = 500),
            entry("d", 30, count = 1, atMs = 100),
        )
        val permuted = listOf(entries[3], entries[0], entries[2], entries[1])

        val first = FontCacheEvictor.evict(entries, capacityBytes = 60, maxItems = MAX_ITEMS)
        val second = FontCacheEvictor.evict(permuted, capacityBytes = 60, maxItems = MAX_ITEMS)

        val a = first as FontCacheState.FontCacheAdvanced
        val b = second as FontCacheState.FontCacheAdvanced
        assertEquals(listOf("d", "c"), a.evictedKeys)
        assertEquals(a.evictedKeys, b.evictedKeys)
        assertEquals(a.totalBytesAfter, b.totalBytesAfter)
    }
}
