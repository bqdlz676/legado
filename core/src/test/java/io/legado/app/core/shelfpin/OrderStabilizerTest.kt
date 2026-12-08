package io.legado.app.core.shelfpin

import io.legado.app.core.shelfpin.order.OrderComparator
import io.legado.app.core.shelfpin.order.OrderKey
import io.legado.app.core.shelfpin.order.OrderRebalance
import io.legado.app.core.shelfpin.order.OrderStabilizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderStabilizerTest {

    private fun key(primary: Int, secondary: Long, bookId: String) =
        OrderKey(primary, secondary, bookId)

    @Test
    fun `comparator 按 primary 升序比较`() {
        val a = key(1, 100L, "x")
        val b = key(2, 100L, "y")
        assertTrue(OrderComparator.compare(a, b) < 0)
        assertTrue(OrderComparator.compare(b, a) > 0)
    }

    @Test
    fun `primary 相同时 secondary 降序比较`() {
        val a = key(1, 200L, "x")
        val b = key(1, 100L, "y")
        assertTrue(OrderComparator.compare(a, b) < 0)
        assertTrue(OrderComparator.compare(b, a) > 0)
    }

    @Test
    fun `前两级相同时 bookId 字典序兜底`() {
        val a = key(1, 100L, "a")
        val b = key(1, 100L, "b")
        assertTrue(OrderComparator.compare(a, b) < 0)
        assertEquals(0, OrderComparator.compare(a, a))
    }

    @Test
    fun `稳定排序：完全相等键保持输入序`() {
        val first = key(1, 100L, "k")
        val second = key(1, 100L, "k")
        val third = key(1, 100L, "k")
        val sorted = OrderStabilizer.stableSort(listOf(first, second, third))
        assertEquals(listOf(first, second, third), sorted)
    }

    @Test
    fun `稳定排序按 comparator 重排且相等键保序`() {
        val input = listOf(
            key(2, 1L, "c"),
            key(1, 1L, "a"),
            key(1, 1L, "a"),
            key(1, 2L, "b")
        )
        val sorted = OrderStabilizer.stableSort(input)
        assertEquals(4, sorted.size)
        assertEquals("b", sorted[0].bookId)
        assertEquals("a", sorted[1].bookId)
        assertEquals("a", sorted[2].bookId)
        assertEquals("c", sorted[3].bookId)
    }

    @Test
    fun `reindex 按 step 均匀重排 primary`() {
        val input = listOf(key(0, 1L, "a"), key(0, 2L, "b"), key(0, 3L, "c"))
        val reindexed = OrderRebalance.reindex(input, 5)
        assertEquals(0, reindexed[0].primary)
        assertEquals(5, reindexed[1].primary)
        assertEquals(10, reindexed[2].primary)
        assertEquals("a", reindexed[0].bookId)
        assertEquals("c", reindexed[2].bookId)
    }

    @Test
    fun `reindex step 小于等于 0 按 10 兜底`() {
        val input = listOf(key(0, 1L, "a"), key(0, 2L, "b"))
        val zero = OrderRebalance.reindex(input, 0)
        assertEquals(0, zero[0].primary)
        assertEquals(10, zero[1].primary)
        val negative = OrderRebalance.reindex(input, -4)
        assertEquals(10, negative[1].primary)
    }

    @Test
    fun `空列表重排与排序均返回空`() {
        assertTrue(OrderStabilizer.stableSort(emptyList()).isEmpty())
        assertTrue(OrderRebalance.reindex(emptyList(), 3).isEmpty())
    }
}
