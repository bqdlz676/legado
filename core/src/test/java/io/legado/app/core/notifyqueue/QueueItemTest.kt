package io.legado.app.core.notifyqueue

import io.legado.app.core.notifyqueue.queueitem.QueueDedupe
import io.legado.app.core.notifyqueue.queueitem.QueueItem
import io.legado.app.core.notifyqueue.queueitem.QueueOrder
import io.legado.app.core.notifyqueue.queueitem.QueueReason
import io.legado.app.core.notifyqueue.queueitem.QueueResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * notifyqueue/queueitem 单测（纯 JVM，只用 org.junit）。
 * 覆盖：复合排序三键次序、同键去重保最新、平票保后到、取消标记剔出计数、
 * 空白 key 拒绝、空输入边界、排序确定性、留痕原因、字段回读、非法时间戳拒绝。
 */
class QueueItemTest {

    private fun item(
        key: String,
        priority: Int,
        dueMs: Long,
        issuedMs: Long,
        canceled: Boolean = false,
        body: String = "",
    ) = QueueItem(key = key, priority = priority, dueMs = dueMs, issuedMs = issuedMs, canceled = canceled, body = body)

    @Test
    fun `复合排序优先级降序在前`() {
        // 低优条目到期更早，仍应排在高优条目之后：优先级是第一排序键。
        val items = listOf(
            item("low", priority = 1, dueMs = 100L, issuedMs = 1L),
            item("high", priority = 9, dueMs = 900L, issuedMs = 2L),
        )
        val ordered = QueueOrder.sort(items)
        assertEquals(listOf("high", "low"), ordered.map { it.key })
    }

    @Test
    fun `同优先级按到期时间升序`() {
        val items = listOf(
            item("later", priority = 5, dueMs = 800L, issuedMs = 1L),
            item("earlier", priority = 5, dueMs = 200L, issuedMs = 2L),
        )
        val ordered = QueueOrder.sort(items)
        assertEquals(listOf("earlier", "later"), ordered.map { it.key })
    }

    @Test
    fun `同优先级同到期按 key 升序`() {
        val items = listOf(
            item("b", priority = 5, dueMs = 300L, issuedMs = 1L),
            item("a", priority = 5, dueMs = 300L, issuedMs = 2L),
        )
        val ordered = QueueOrder.sort(items)
        assertEquals(listOf("a", "b"), ordered.map { it.key })
    }

    @Test
    fun `同键去重保留最新入队态`() {
        val prepared = QueueDedupe.prepare(
            listOf(
                item("k1", priority = 1, dueMs = 100L, issuedMs = 10L, body = "旧态"),
                item("k1", priority = 2, dueMs = 120L, issuedMs = 30L, body = "新态"),
            ),
        )
        val result = prepared as QueueResult.Prepared
        assertEquals(1, result.items.size)
        assertEquals("新态", result.items.first().body)
        assertEquals(2, result.items.first().priority)
        assertEquals(30L, result.items.first().issuedMs)
    }

    @Test
    fun `同刻平票保后到者`() {
        val prepared = QueueDedupe.prepare(
            listOf(
                item("k1", priority = 1, dueMs = 100L, issuedMs = 20L, body = "先到"),
                item("k1", priority = 3, dueMs = 100L, issuedMs = 20L, body = "后到"),
            ),
        )
        val result = prepared as QueueResult.Prepared
        assertEquals("后到", result.items.first().body)
    }

    @Test
    fun `取消标记剔出活动队列并计数`() {
        val prepared = QueueDedupe.prepare(
            listOf(
                item("keep", priority = 1, dueMs = 100L, issuedMs = 1L),
                item("gone", priority = 1, dueMs = 100L, issuedMs = 2L, canceled = true),
            ),
        )
        val result = prepared as QueueResult.Prepared
        assertEquals(1, result.items.size)
        assertEquals("keep", result.items.first().key)
        assertEquals(1, result.canceledCount)
        assertTrue(result.trace.any { it.reason == QueueReason.CANCELED })
    }

    @Test
    fun `空白 key 整版拒绝`() {
        val prepared = QueueDedupe.prepare(
            listOf(item("  ", priority = 1, dueMs = 100L, issuedMs = 1L)),
        )
        assertTrue(prepared is QueueResult.InvalidKey)
        val invalid = prepared as QueueResult.InvalidKey
        assertEquals(1, invalid.badKeys.size)
        assertTrue(invalid.reason.isNotBlank())
    }

    @Test
    fun `空输入返空边界态并留痕`() {
        val prepared = QueueDedupe.prepare(emptyList())
        assertTrue(prepared is QueueResult.EmptyInput)
        val empty = prepared as QueueResult.EmptyInput
        assertEquals(QueueReason.EMPTY_INPUT, empty.trace.first().reason)
        assertTrue(empty.trace.first().detail.isNotBlank())
    }

    @Test
    fun `去重计数与留痕一致`() {
        val prepared = QueueDedupe.prepare(
            listOf(
                item("a", priority = 1, dueMs = 100L, issuedMs = 1L),
                item("b", priority = 1, dueMs = 100L, issuedMs = 2L),
                item("a", priority = 1, dueMs = 110L, issuedMs = 3L),
            ),
        )
        val result = prepared as QueueResult.Prepared
        assertEquals(2, result.items.size)
        assertEquals(1, result.dedupedCount)
        assertTrue(result.trace.any { it.reason == QueueReason.DEDUPED && it.key == "a" })
    }

    @Test
    fun `两次准备次序一致确定性落位`() {
        val source = listOf(
            item("c", priority = 2, dueMs = 300L, issuedMs = 1L),
            item("a", priority = 2, dueMs = 100L, issuedMs = 2L),
            item("b", priority = 5, dueMs = 200L, issuedMs = 3L),
        )
        val first = QueueDedupe.prepare(source) as QueueResult.Prepared
        val second = QueueDedupe.prepare(source) as QueueResult.Prepared
        assertEquals(first.items.map { it.key }, second.items.map { it.key })
        assertEquals(listOf("b", "a", "c"), first.items.map { it.key })
    }

    @Test
    fun `保留条目留痕 KEPT`() {
        val prepared = QueueDedupe.prepare(
            listOf(item("k1", priority = 1, dueMs = 100L, issuedMs = 1L)),
        )
        val result = prepared as QueueResult.Prepared
        assertTrue(result.trace.any { it.reason == QueueReason.KEPT })
    }

    @Test
    fun `活动标记回读`() {
        val active = item("k1", priority = 1, dueMs = 100L, issuedMs = 1L)
        val canceled = item("k2", priority = 1, dueMs = 100L, issuedMs = 2L, canceled = true)
        assertTrue(active.active())
        assertFalse(canceled.active())
    }

    @Test
    fun `非法时间戳构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            QueueItem(key = "k1", priority = 1, dueMs = 0L, issuedMs = 1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            QueueItem(key = "k1", priority = 1, dueMs = 100L, issuedMs = -5L)
        }
    }
}
