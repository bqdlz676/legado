package io.legado.app.core.notifyqueue

import io.legado.app.core.notifyqueue.deliver.DeliverPhase
import io.legado.app.core.notifyqueue.deliver.DeliverReason
import io.legado.app.core.notifyqueue.deliver.DeliverResult
import io.legado.app.core.notifyqueue.deliver.DeliverRetry
import io.legado.app.core.notifyqueue.deliver.DeliverState
import io.legado.app.core.notifyqueue.deliver.DeliverTask
import io.legado.app.core.notifyqueue.deliver.RetryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * notifyqueue/deliver 单测（纯 JVM，只用 org.junit）。
 * 覆盖：四相判定边界、宽限内可投递、过期不可投递、失败回队计数递增、
 * 未达上限重排带退避、达上限废弃、批量分相与过期键单列、空输入留痕、
 * 非法任务拒绝、退避倍增与封顶、字段回读。
 */
class DeliverDispatchTest {

    private val nowMs: Long = 1_000_000_000_000L
    private val baseMs: Long = DeliverRetry.DEFAULT_BACKOFF_BASE_MS

    private fun task(
        key: String,
        dueMs: Long,
        graceMs: Long = 60_000L,
        attempts: Int = 0,
        maxAttempts: Int = 3,
        payload: String = "",
    ) = DeliverTask(key = key, dueMs = dueMs, graceMs = graceMs, attempts = attempts, maxAttempts = maxAttempts, payload = payload)

    @Test
    fun `未到期相位 UPCOMING`() {
        val phase = DeliverState.evaluate(task("k1", dueMs = nowMs + 60_000L), nowMs)
        assertEquals(DeliverPhase.UPCOMING, phase)
        assertTrue(phase.deliverable())
    }

    @Test
    fun `到期时刻相位 DUE`() {
        val phase = DeliverState.evaluate(task("k1", dueMs = nowMs), nowMs)
        assertEquals(DeliverPhase.DUE, phase)
        assertTrue(phase.deliverable())
    }

    @Test
    fun `宽限内相位 IN_GRACE`() {
        val phase = DeliverState.evaluate(task("k1", dueMs = nowMs - 30_000L, graceMs = 60_000L), nowMs)
        assertEquals(DeliverPhase.IN_GRACE, phase)
        assertTrue(phase.deliverable())
    }

    @Test
    fun `超过宽限相位 EXPIRED`() {
        val phase = DeliverState.evaluate(task("k1", dueMs = nowMs - 120_000L, graceMs = 60_000L), nowMs)
        assertEquals(DeliverPhase.EXPIRED, phase)
        assertTrue(!phase.deliverable())
    }

    @Test
    fun `宽限为零到期即过期边界`() {
        val due = DeliverState.evaluate(task("k1", dueMs = nowMs, graceMs = 0L), nowMs)
        val past = DeliverState.evaluate(task("k2", dueMs = nowMs - 1L, graceMs = 0L), nowMs)
        assertEquals(DeliverPhase.DUE, due)
        assertEquals(DeliverPhase.EXPIRED, past)
    }

    @Test
    fun `失败回队计数递增且重排`() {
        val outcome = DeliverRetry.onFailure(task("k1", dueMs = nowMs, attempts = 0, maxAttempts = 3), nowMs)
        assertEquals(RetryStatus.RETRY_QUEUED, outcome.status)
        assertEquals(1, outcome.attempts)
        assertTrue(outcome.nextTask != null)
        assertEquals(1, outcome.nextTask?.attempts)
    }

    @Test
    fun `首次退避等于基数`() {
        val outcome = DeliverRetry.onFailure(task("k1", dueMs = nowMs, attempts = 0, maxAttempts = 3), nowMs)
        assertEquals(baseMs, outcome.backoffMs)
    }

    @Test
    fun `第二次退避倍增翻倍`() {
        val outcome = DeliverRetry.onFailure(task("k1", dueMs = nowMs, attempts = 1, maxAttempts = 4), nowMs)
        assertEquals(2 * baseMs, outcome.backoffMs)
        assertEquals(2, outcome.attempts)
    }

    @Test
    fun `达失败上限判废弃不回队`() {
        val outcome = DeliverRetry.onFailure(task("k1", dueMs = nowMs, attempts = 2, maxAttempts = 3), nowMs)
        assertEquals(RetryStatus.GIVEN_UP, outcome.status)
        assertNull(outcome.nextTask)
        assertEquals(0L, outcome.backoffMs)
        assertEquals(3, outcome.attempts)
    }

    @Test
    fun `退避移位封顶在五档`() {
        val outcome = DeliverRetry.onFailure(task("k1", dueMs = nowMs, attempts = 10, maxAttempts = 20), nowMs)
        assertEquals(RetryStatus.RETRY_QUEUED, outcome.status)
        assertEquals(baseMs * 32, outcome.backoffMs)
    }

    @Test
    fun `批量分相过期键单列`() {
        val result = DeliverState.sweep(
            listOf(
                task("fresh", dueMs = nowMs + 60_000L),
                task("stale", dueMs = nowMs - 120_000L, graceMs = 60_000L),
            ),
            nowMs,
        )
        val batch = result as DeliverResult.Batch
        assertEquals(1, batch.items.size)
        assertEquals(listOf("stale"), batch.expiredKeys)
        assertEquals("fresh", batch.items.first().task.key)
    }

    @Test
    fun `批次条目按 key 升序落位`() {
        val result = DeliverState.sweep(
            listOf(
                task("b", dueMs = nowMs),
                task("a", dueMs = nowMs),
            ),
            nowMs,
        )
        val batch = result as DeliverResult.Batch
        assertEquals(listOf("a", "b"), batch.items.map { it.task.key })
    }

    @Test
    fun `空输入留痕空输入原因`() {
        val result = DeliverState.sweep(emptyList(), nowMs)
        assertTrue(result is DeliverResult.EmptyInput)
        val empty = result as DeliverResult.EmptyInput
        assertEquals(DeliverReason.EMPTY_INPUT, empty.trace.first().reason)
    }

    @Test
    fun `空白任务 key 整版拒绝`() {
        val result = DeliverState.sweep(listOf(task("  ", dueMs = nowMs)), nowMs)
        assertTrue(result is DeliverResult.InvalidTask)
    }

    @Test
    fun `非法数值阈值构造拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            DeliverTask(key = "k1", dueMs = nowMs, graceMs = -1L, attempts = 0, maxAttempts = 3)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DeliverTask(key = "k1", dueMs = nowMs, graceMs = 60_000L, attempts = -1, maxAttempts = 3)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DeliverTask(key = "k1", dueMs = nowMs, graceMs = 60_000L, attempts = 0, maxAttempts = 0)
        }
    }

    @Test
    fun `批次留痕相位原因齐全`() {
        val result = DeliverState.sweep(
            listOf(
                task("fresh", dueMs = nowMs + 60_000L),
                task("stale", dueMs = nowMs - 120_000L, graceMs = 60_000L),
            ),
            nowMs,
        )
        val batch = result as DeliverResult.Batch
        assertTrue(batch.trace.any { it.reason == DeliverReason.UPCOMING })
        assertTrue(batch.trace.any { it.reason == DeliverReason.EXPIRED })
    }
}
