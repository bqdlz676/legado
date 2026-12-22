package io.legado.app.core.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NAV-NEG-01 推荐负反馈三件套内核测试（纯 JVM）。
 * 断言：登记覆盖旧条目；同书换原因覆盖；撤销后置无效但留档；生效判定；
 * 隔离口径与生效范围 / 失败重试文案在位。
 */
class NegativeFeedbackTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `record adds entry and replaces previous reason for same book`() {
        var entries = NegativeFeedbackPolicy.record(
            emptyList(),
            "book-1",
            NegativeReason.NOT_INTERESTED,
            now,
        )
        entries = NegativeFeedbackPolicy.record(
            entries,
            "book-1",
            NegativeReason.LOW_QUALITY,
            now + 1,
        )
        assertEquals(1, entries.size)
        val active = NegativeFeedbackPolicy.activeFor(entries, "book-1")
        assertNotNull(active)
        assertEquals(NegativeReason.LOW_QUALITY, active!!.reason)
        assertEquals(now + 1, active.timestamp)
    }

    @Test
    fun `record keeps entries for other books`() {
        var entries = NegativeFeedbackPolicy.record(
            emptyList(),
            "book-1",
            NegativeReason.REPEATED,
            now,
        )
        entries = NegativeFeedbackPolicy.record(
            entries,
            "book-2",
            NegativeReason.WRONG_CATEGORY,
            now,
        )
        assertEquals(2, entries.size)
        assertTrue(NegativeFeedbackPolicy.isSuppressed(entries, "book-1"))
        assertTrue(NegativeFeedbackPolicy.isSuppressed(entries, "book-2"))
    }

    @Test
    fun `blank book key returns entries unchanged`() {
        val entries = NegativeFeedbackPolicy.record(
            listOf(NegativeFeedbackEntry("book-1", NegativeReason.OTHER, now)),
            "   ",
            NegativeReason.OTHER,
            now,
        )
        assertEquals(1, entries.size)
    }

    @Test
    fun `revoke marks inactive but retains record`() {
        var entries = NegativeFeedbackPolicy.record(
            emptyList(),
            "book-1",
            NegativeReason.NOT_INTERESTED,
            now,
        )
        entries = NegativeFeedbackPolicy.revoke(entries, "book-1", now + 2)
        assertNull(NegativeFeedbackPolicy.activeFor(entries, "book-1"))
        assertFalse(NegativeFeedbackPolicy.isSuppressed(entries, "book-1"))
        assertTrue(NegativeFeedbackPolicy.retainedAfterRevoke(entries, "book-1"))
    }

    @Test
    fun `revoke without entry leaves list unchanged`() {
        val entries = NegativeFeedbackPolicy.revoke(emptyList(), "book-1", now)
        assertTrue(entries.isEmpty())
    }

    @Test
    fun `policy constants are private and actionable`() {
        assertTrue(NegativeFeedbackPolicy.IS_PRIVATE_TO_REVIEW)
        assertTrue(NegativeFeedbackPolicy.SCOPE_LABEL.isNotBlank())
        assertTrue(NegativeFeedbackPolicy.SAVE_FAILURE_MESSAGE.isNotBlank())
    }

    @Test
    fun `reason labels are distinct and non blank`() {
        val reasons = enumValues<NegativeReason>()
        val labels = reasons.map { it.label }
        assertEquals(reasons.size, labels.distinct().size)
        assertTrue(labels.all { it.isNotBlank() })
    }
}
