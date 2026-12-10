package io.legado.app.core.host.thumb.cache

import io.legado.app.core.host.thumb.size.ThumbQuality
import io.legado.app.core.host.thumb.size.ThumbSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缓存策略单测：键串化、LRU 淘汰、预算均分 / 加权 / 下限、淘汰确定性逐条对照判据。
 */
class ThumbCacheTest {

    private fun key(bookId: String, version: Int = 1) =
        ThumbKey(bookId, ThumbSpec(100, 150, ThumbQuality.MEDIUM), version)

    @Test
    fun `key serialize is stable and round trips`() {
        val k = key("book-a", 3)
        val first = k.serialize()
        val second = key("book-a", 3).serialize()
        assertEquals(first, second)
        assertEquals(k, ThumbKey.parse(first))
    }

    @Test
    fun `key parse rejects malformed input`() {
        assertNull(ThumbKey.parse(null))
        assertNull(ThumbKey.parse("book-a|100x150|MEDIUM"))
        assertNull(ThumbKey.parse("book-a|100x150|NOPE|v1"))
        assertNull(ThumbKey.parse("book-a|badx150|MEDIUM|v1"))
    }

    @Test
    fun `index records entry size and used time`() {
        val index = ThumbCacheIndex(3)
        val evicted = index.record(key("a"), 128L, 1000L)
        assertTrue(evicted.isEmpty())
        assertEquals(1, index.entryCount)
        assertEquals(128L, index.sizeBytes(key("a")))
        assertEquals(1000L, index.lastUsedMs(key("a")))
    }

    @Test
    fun `lru evicts eldest when capacity exceeded`() {
        val index = ThumbCacheIndex(2)
        index.record(key("a"), 100L, 1L)
        index.record(key("b"), 200L, 2L)
        val evicted = index.record(key("c"), 300L, 3L)
        assertEquals(listOf(key("a")), evicted)
        assertEquals(setOf(key("b"), key("c")), index.snapshot().keys)
    }

    @Test
    fun `touch refreshes lru order so touched book survives`() {
        val index = ThumbCacheIndex(2)
        index.record(key("a"), 100L, 1L)
        index.record(key("b"), 200L, 2L)
        assertTrue(index.touch(key("a"), 3L))
        val evicted = index.record(key("c"), 300L, 4L)
        assertEquals(listOf(key("b")), evicted)
        assertEquals(setOf(key("a"), key("c")), index.snapshot().keys)
    }

    @Test
    fun `touch missing key returns false and adds nothing`() {
        val index = ThumbCacheIndex(2)
        assertFalse(index.touch(key("ghost"), 1L))
        assertEquals(0, index.entryCount)
    }

    @Test
    fun `index rejects non-positive capacity`() {
        assertThrows(IllegalArgumentException::class.java) { ThumbCacheIndex(0) }
    }

    @Test
    fun `budget even split divides by book count`() {
        val budget = ThumbBudget(totalBytes = 1000, minPerBook = 0)
        val alloc = budget.allocate(4)
        assertEquals(listOf(250L, 250L, 250L, 250L), alloc)
    }

    @Test
    fun `budget weighted favors hot book and preserves total`() {
        val budget = ThumbBudget(totalBytes = 100, minPerBook = 0, mode = BudgetMode.WEIGHTED)
        val alloc = budget.allocate(2, listOf(3.0, 1.0))
        assertTrue(alloc[0] > alloc[1])
        assertEquals(100L, alloc.sum())
    }

    @Test
    fun `positiveInf heat weight falls back to one without overflow`() {
        val budget = ThumbBudget(totalBytes = 100, minPerBook = 0, mode = BudgetMode.WEIGHTED)
        val alloc = budget.allocate(2, listOf(Double.POSITIVE_INFINITY, 1.0))
        assertEquals(2, alloc.size)
        assertTrue(alloc.all { it >= 0L })
        assertEquals(100L, alloc.sum())
        // Inf 热度回落等权 1.0，两本均分；权重若未被挡，Inf/Inf=NaN 份额会压出不等分配。
        assertEquals(alloc[0], alloc[1])
    }

    @Test
    fun `negativeInf heat weight falls back to one conserving total`() {
        val budget = ThumbBudget(totalBytes = 100, minPerBook = 0, mode = BudgetMode.WEIGHTED)
        val alloc = budget.allocate(2, listOf(Double.NEGATIVE_INFINITY, 2.0))
        assertEquals(2, alloc.size)
        assertTrue(alloc.all { it >= 0L })
        assertEquals(100L, alloc.sum())
        // -Inf 热度按 KDoc 回落权重 1.0，另一本 2.0 有效；加权份额 100×1/3、100×2/3，
        // 向下取整后余数归小数大者，得 [33, 67]；总额 100L 守恒。
        assertEquals(listOf(33L, 67L), alloc)
    }

    @Test
    fun `budget enforces per-book floor even under tight total`() {
        val budget = ThumbBudget(totalBytes = 10, minPerBook = 4)
        val alloc = budget.allocate(4)
        assertEquals(4, alloc.size)
        assertTrue(alloc.all { it >= 4L })
    }

    @Test
    fun `evict orders cold before hot`() {
        val entries = listOf(
            ThumbEvict.Entry(key("a"), 100L, 10L),
            ThumbEvict.Entry(key("b"), 50L, 20L),
            ThumbEvict.Entry(key("c"), 200L, 30L),
        )
        val ordered = ThumbEvict.order(entries)
        assertEquals(listOf(key("b"), key("a"), key("c")), ordered.map { it.key })
    }

    @Test
    fun `evict tie breaks by key dictionary order`() {
        val entries = listOf(
            ThumbEvict.Entry(key("b"), 100L, 20L),
            ThumbEvict.Entry(key("a"), 100L, 10L),
        )
        val ordered = ThumbEvict.order(entries)
        assertEquals(listOf(key("a"), key("b")), ordered.map { it.key })
    }

    @Test
    fun `coldest clamps count and ignores non-positive n`() {
        val entries = listOf(
            ThumbEvict.Entry(key("a"), 100L, 10L),
            ThumbEvict.Entry(key("b"), 50L, 20L),
        )
        assertEquals(listOf(key("b")), ThumbEvict.coldest(entries, 1).map { it.key })
        assertTrue(ThumbEvict.coldest(entries, 0).isEmpty())
        assertEquals(2, ThumbEvict.coldest(entries, 99).size)
    }
}
