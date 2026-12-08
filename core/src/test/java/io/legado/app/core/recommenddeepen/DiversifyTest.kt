package io.legado.app.core.recommenddeepen

import io.legado.app.core.recommenddeepen.diversify.DiversifyCap
import io.legado.app.core.recommenddeepen.diversify.DiversifyItem
import io.legado.app.core.recommenddeepen.diversify.DiversifyReason
import io.legado.app.core.recommenddeepen.diversify.DiversifyReorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * recommenddeepen/diversify 单测（纯 JVM，只用 org.junit）。
 * 覆盖：空输入、约束构造校验、分数降序贪心、同类连续上限、撞上限让位留痕、
 * 选不满放宽兜底、候选不丢失、同分 id 稳定序。
 */
class DiversifyTest {

    private fun item(id: String, category: String, score: Double) =
        DiversifyItem(id = id, category = category, score = score)

    @Test
    fun `空输入返空序并留痕`() {
        val result = DiversifyReorder.reorder(emptyList(), DiversifyCap(maxConsecutive = 1))
        assertTrue(result.ordered.isEmpty())
        assertFalse(result.relaxed)
        assertEquals(1, result.trace.size)
        assertEquals(DiversifyReason.EMPTY_INPUT, result.trace.first().reason)
    }

    @Test
    fun `连续上限小于一构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) { DiversifyCap(maxConsecutive = 0) }
    }

    @Test
    fun `本就多样保持分数降序`() {
        val items = listOf(
            item("a1", "武侠", 0.9),
            item("b1", "科幻", 0.8),
            item("c1", "历史", 0.7),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(1))
        assertEquals(listOf("a1", "b1", "c1"), result.ordered.map { it.id })
        assertFalse(result.relaxed)
        assertEquals(0, result.deferredCount)
    }

    @Test
    fun `同类连续达上限后让位异分类`() {
        val items = listOf(
            item("a1", "武侠", 0.9),
            item("a2", "武侠", 0.8),
            item("b1", "科幻", 0.7),
            item("a3", "武侠", 0.6),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(1))
        assertEquals(listOf("a1", "b1", "a2", "a3"), result.ordered.map { it.id })
        // 末位 a3 仍是武侠，落位 a2 后同类连续已达上限，剩余同质候选严格档选不满，触发放宽兜底。
        assertTrue(result.relaxed)
        assertEquals(1, result.deferredCount)
        assertTrue(result.trace.any { it.reason == DiversifyReason.DEFERRED_CAP })
    }

    @Test
    fun `全同类选不满放宽约束兜底`() {
        val items = listOf(
            item("a1", "武侠", 0.9),
            item("a2", "武侠", 0.8),
            item("a3", "武侠", 0.7),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(1))
        assertTrue(result.relaxed)
        assertEquals(2, result.deferredCount)
        assertEquals(3, result.ordered.size)
        assertTrue(result.trace.any { it.reason == DiversifyReason.RELAXED_PICK })
    }

    @Test
    fun `重排不丢候选`() {
        val items = listOf(
            item("a1", "武侠", 0.9),
            item("a2", "武侠", 0.8),
            item("b1", "科幻", 0.7),
            item("a3", "武侠", 0.6),
            item("b2", "科幻", 0.5),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(1))
        assertEquals(items.size, result.ordered.size)
        assertEquals(items.map { it.id }.toSet(), result.ordered.map { it.id }.toSet())
    }

    @Test
    fun `同分按 id 升序稳定落位`() {
        val items = listOf(
            item("b1", "科幻", 0.8),
            item("a1", "武侠", 0.8),
            item("a2", "武侠", 0.8),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(2))
        assertEquals(listOf("a1", "a2", "b1"), result.ordered.map { it.id })
    }

    @Test
    fun `严格档落位留痕为 KEPT`() {
        val items = listOf(
            item("a1", "武侠", 0.9),
            item("b1", "科幻", 0.8),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(2))
        assertEquals(2, result.trace.count { it.reason == DiversifyReason.KEPT })
    }

    @Test
    fun `上限二时同类连续不超二`() {
        val items = listOf(
            item("a1", "武侠", 0.9),
            item("a2", "武侠", 0.85),
            item("a3", "武侠", 0.8),
            item("b1", "科幻", 0.7),
            item("a4", "武侠", 0.6),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(2))
        val ids = result.ordered.map { it.id }
        // 前两位武侠落位后，第三位武侠必须让位给科幻。
        assertEquals(listOf("a1", "a2", "b1", "a3", "a4"), ids)
        assertFalse(result.relaxed)
    }

    @Test
    fun `放宽回执计数与留痕一致`() {
        val items = listOf(
            item("a1", "武侠", 0.9),
            item("a2", "武侠", 0.8),
            item("a3", "武侠", 0.7),
            item("b1", "科幻", 0.6),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(1))
        val relaxedPicks = result.trace.count { it.reason == DiversifyReason.RELAXED_PICK }
        assertEquals(result.deferredCount, relaxedPicks)
        assertTrue(result.relaxed)
    }

    @Test
    fun `留痕详情恒非空白`() {
        val items = listOf(item("a1", "武侠", 0.9), item("a2", "武侠", 0.8))
        val result = DiversifyReorder.reorder(items, DiversifyCap(1))
        assertTrue(result.trace.all { it.detail.isNotBlank() })
    }

    @Test
    fun `混合分类放宽后仍按分数次序落位`() {
        val items = listOf(
            item("a1", "武侠", 0.95),
            item("a2", "武侠", 0.9),
            item("a3", "武侠", 0.85),
            item("a4", "武侠", 0.8),
        )
        val result = DiversifyReorder.reorder(items, DiversifyCap(1))
        assertEquals(listOf("a1", "a2", "a3", "a4"), result.ordered.map { it.id })
        assertTrue(result.relaxed)
    }
}
