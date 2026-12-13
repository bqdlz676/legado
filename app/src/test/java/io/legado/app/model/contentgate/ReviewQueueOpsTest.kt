package io.legado.app.model.contentgate

import io.legado.app.model.ContentGate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 复核队列纯集合运算单测（R62）。
 *
 * 不触碰 CacheManager / appDb / Android 运行时；只核对入账去重、已处置不复活、
 * 上限淘汰与处置标记变换。
 */
class ReviewQueueOpsTest {

    private fun entry(
        key: String,
        at: Long,
        disposition: String = ContentGate.REVIEW_PENDING,
    ) = ContentGate.ReviewEntry(
        recordKey = key,
        kind = ContentGate.Kind.MEDIA_URL,
        sourceUrl = "https://example.com/$key",
        excerpt = "片段",
        ruleId = "RULE",
        ruleName = "规则",
        reason = "待复核",
        capturedAt = at,
        bookUrl = null,
        bookName = null,
        chapterUrl = null,
        chapterTitle = null,
        disposition = disposition,
        resolvedAt = 0L,
        resolvedNote = null,
    )

    @Test
    fun `new entry is appended`() {
        val queue = ReviewQueueOps.upsert(emptyList(), entry("a", 1), 200)
        assertEquals(1, queue.size)
        assertEquals("a", queue.first().recordKey)
    }

    @Test
    fun `pending duplicate refreshes timestamp`() {
        val first = ReviewQueueOps.upsert(emptyList(), entry("a", 1), 200)
        val second = ReviewQueueOps.upsert(first, entry("a", 99), 200)
        assertEquals(1, second.size)
        assertEquals(99, second.first().capturedAt)
    }

    @Test
    fun `resolved entry is not resurrected by new review`() {
        val resolved = ReviewQueueOps.upsert(
            emptyList(),
            entry("a", 1, ContentGate.REVIEW_ALLOWED),
            200,
        )
        val requeued = ReviewQueueOps.upsert(resolved, entry("a", 99), 200)
        assertEquals(1, requeued.size)
        assertEquals(ContentGate.REVIEW_ALLOWED, requeued.first().disposition)
        assertEquals(1, requeued.first().capturedAt)
    }

    @Test
    fun `cap evicts oldest entries beyond max`() {
        var queue = listOf(entry("a", 1), entry("b", 2), entry("c", 3))
        queue = ReviewQueueOps.upsert(queue, entry("d", 4), 3)
        assertEquals(3, queue.size)
        assertTrue(queue.none { it.recordKey == "a" })
        assertEquals(setOf("b", "c", "d"), queue.map { it.recordKey }.toSet())
    }

    @Test
    fun `resolve marks disposition resolvedAt and note`() {
        val queue = ReviewQueueOps.upsert(emptyList(), entry("a", 1), 200)
        val resolved = ReviewQueueOps.resolve(queue, "a", ContentGate.REVIEW_DROPPED, 1234L, "人工拦截")
        assertEquals(ContentGate.REVIEW_DROPPED, resolved.first().disposition)
        assertEquals(1234L, resolved.first().resolvedAt)
        assertEquals("人工拦截", resolved.first().resolvedNote)
    }

    @Test
    fun `resolve missing key keeps queue unchanged`() {
        val queue = ReviewQueueOps.upsert(emptyList(), entry("a", 1), 200)
        val resolved = ReviewQueueOps.resolve(queue, "missing", ContentGate.REVIEW_IGNORED, 5L, "忽略")
        assertEquals(1, resolved.size)
        assertNull(resolved.first().resolvedNote)
    }
}
