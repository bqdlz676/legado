package io.legado.app.core.host.progressmerge.apply

import io.legado.app.core.host.progressmerge.record.ProgressRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * apply 子包单测：计划聚合与幂等标记、写回前守卫、留痕、重试退避序列。
 * 全部用固定 nowMs 入参，不读系统钟；测试框架仅 org.junit。
 */
class ProgressMergeApplyTest {

    private val nowMs: Long = 10_000L

    private fun rec(
        bookId: String = "b1",
        chapter: Int = 1,
        offset: Int = 20,
        atMs: Long = 5_000L,
        deviceId: String = "dev-a",
        manualJump: Boolean = false,
    ) = ProgressRecord(bookId, chapter, offset, atMs, deviceId, manualJump)

    @Test
    fun `plan marks absent book as non idempotent`() {
        val plan = ApplyPlan.from(listOf(rec()), observedVersion = 3L, current = emptyMap())
        assertEquals(1, plan.size)
        assertFalse(plan.entries.single().idempotent)
        assertEquals(3L, plan.entries.single().observedVersion)
    }

    @Test
    fun `plan marks same position and jump source as idempotent`() {
        val current = mapOf("b1" to rec(atMs = 4_000L))
        val plan = ApplyPlan.from(listOf(rec(atMs = 5_000L)), observedVersion = 3L, current = current)
        assertTrue(plan.entries.single().idempotent)
    }

    @Test
    fun `plan marks different position as non idempotent`() {
        val current = mapOf("b1" to rec(offset = 10))
        val plan = ApplyPlan.from(listOf(rec(offset = 30)), observedVersion = 3L, current = current)
        assertFalse(plan.entries.single().idempotent)
    }

    @Test
    fun `plan marks different jump source as non idempotent`() {
        val current = mapOf("b1" to rec(manualJump = false))
        val plan = ApplyPlan.from(listOf(rec(manualJump = true)), observedVersion = 3L, current = current)
        assertFalse(plan.entries.single().idempotent)
    }

    @Test
    fun `plan groups entries by book`() {
        val plan = ApplyPlan.from(
            listOf(rec(bookId = "b1"), rec(bookId = "b2"), rec(bookId = "b1")),
            observedVersion = 1L,
            current = emptyMap(),
        )
        val byBook = plan.byBook()
        assertEquals(2, byBook.size)
        assertEquals(2, byBook["b1"]!!.size)
        assertEquals(1, plan.forBook("b2").size)
        assertTrue(plan.forBook("ghost").isEmpty())
    }

    @Test
    fun `guard passes when version unchanged book exists and in bounds`() {
        val entry = PlanEntry(rec(), observedVersion = 7L, idempotent = false)
        val verdict = ApplyGuard().check(entry, currentVersion = 7L, bookExists = true, maxChapter = 5, maxOffset = 100)
        assertTrue(verdict.pass)
        assertEquals(GuardVerdictReason.Ok, verdict.reason)
    }

    @Test
    fun `guard rejects version changed`() {
        val entry = PlanEntry(rec(), observedVersion = 7L, idempotent = false)
        val verdict = ApplyGuard().check(entry, currentVersion = 9L, bookExists = true, maxChapter = 5, maxOffset = 100)
        assertFalse(verdict.pass)
        assertEquals(GuardVerdictReason.VersionChanged, verdict.reason)
        assertTrue(verdict.message.contains("版本已变"))
    }

    @Test
    fun `guard rejects missing book`() {
        val entry = PlanEntry(rec(), observedVersion = 7L, idempotent = false)
        val verdict = ApplyGuard().check(entry, currentVersion = 7L, bookExists = false, maxChapter = 5, maxOffset = 100)
        assertFalse(verdict.pass)
        assertEquals(GuardVerdictReason.MissingBook, verdict.reason)
    }

    @Test
    fun `guard rejects out of chapter bounds`() {
        val entry = PlanEntry(rec(chapter = 5), observedVersion = 7L, idempotent = false)
        val verdict = ApplyGuard().check(entry, currentVersion = 7L, bookExists = true, maxChapter = 3, maxOffset = 100)
        assertFalse(verdict.pass)
        assertEquals(GuardVerdictReason.OutOfBounds, verdict.reason)
    }

    @Test
    fun `guard rejects out of offset bounds`() {
        val entry = PlanEntry(rec(offset = 40), observedVersion = 7L, idempotent = false)
        val verdict = ApplyGuard().check(entry, currentVersion = 7L, bookExists = true, maxChapter = 5, maxOffset = 30)
        assertFalse(verdict.pass)
        assertEquals(GuardVerdictReason.OutOfBounds, verdict.reason)
    }

    @Test
    fun `unknown bound skips bound check and passes`() {
        val entry = PlanEntry(rec(chapter = 99, offset = 9_999), observedVersion = 7L, idempotent = false)
        val verdict = ApplyGuard().check(entry, currentVersion = 7L, bookExists = true, maxChapter = -1, maxOffset = -1)
        assertTrue(verdict.pass)
        assertEquals(GuardVerdictReason.Ok, verdict.reason)
    }

    @Test
    fun `trace records success and failure counts`() {
        val trace = ApplyTrace.Empty
            .record("b1", "dev-a", ok = true, reason = "校验通过", nowMs = nowMs)
            .record("b2", "dev-b", ok = false, reason = "版本已变", nowMs = nowMs + 1)
        assertEquals(1, trace.successCount)
        assertEquals(1, trace.failureCount)
        assertEquals(2, trace.snapshot().size)
        assertEquals("dev-b", trace.snapshot()[1].deviceId)
    }

    @Test
    fun `empty trace is identity with zero counts`() {
        assertEquals(0, ApplyTrace.Empty.successCount)
        assertEquals(0, ApplyTrace.Empty.failureCount)
        assertTrue(ApplyTrace.Empty.snapshot().isEmpty())
    }

    @Test
    fun `retry shouldRetry follows max attempts`() {
        val retry = ApplyRetry(maxAttempts = 3, backoffStepMs = 1_000L)
        assertTrue(retry.shouldRetry(1))
        assertTrue(retry.shouldRetry(2))
        assertFalse(retry.shouldRetry(3))
    }

    @Test
    fun `retry backoff sequence doubles each attempt`() {
        val retry = ApplyRetry(maxAttempts = 4, backoffStepMs = 1_000L)
        assertEquals(1_000L, retry.delayMs(1))
        assertEquals(2_000L, retry.delayMs(2))
        assertEquals(4_000L, retry.delayMs(3))
    }

    @Test
    fun `retry next attempt time advances by backoff`() {
        val retry = ApplyRetry(maxAttempts = 3, backoffStepMs = 1_000L)
        assertEquals(nowMs + 1_000L, retry.retryAtMs(1, nowMs))
        assertEquals(nowMs + 2_000L, retry.retryAtMs(2, nowMs))
    }
}
