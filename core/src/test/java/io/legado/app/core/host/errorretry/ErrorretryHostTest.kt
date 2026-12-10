package io.legado.app.core.host.errorretry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 重试策略单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ErrorretryHostTest {

    private fun host() = ErrorretryHost()

    @Test
    fun `initial state is empty with placeholder record`() {
        val h = host()
        assertEquals(ErrorretryHostState.Empty, h.hostState)
        assertEquals("", h.state.latest.fallbackAction)
        assertTrue(h.state.history.isEmpty())
    }

    @Test
    fun `network policy is retryable with three backoff steps`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 100L))
        val p = h.state.latest
        assertTrue(p.retryable)
        assertEquals(3, p.backoffMs.size)
        assertEquals(500L, p.backoffMs[0])
        assertEquals(1500L, p.backoffMs[1])
        assertEquals(3000L, p.backoffMs[2])
        assertEquals(3, p.maxAttempts)
        assertEquals("retry-download", p.fallbackAction)
        assertEquals(ErrorretryHostState.Degraded, h.hostState)
    }

    @Test
    fun `parse policy is retryable with two backoff steps`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.PARSE, 100L))
        val p = h.state.latest
        assertTrue(p.retryable)
        assertEquals(2, p.backoffMs.size)
        assertEquals(200L, p.backoffMs[0])
        assertEquals(600L, p.backoffMs[1])
        assertEquals(2, p.maxAttempts)
        assertEquals("reload-chapter", p.fallbackAction)
    }

    @Test
    fun `source rule policy is non retryable with switch source action`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.SOURCE_RULE, 100L))
        val p = h.state.latest
        assertFalse(p.retryable)
        assertTrue(p.backoffMs.isEmpty())
        assertEquals(0, p.maxAttempts)
        assertEquals("switch-source", p.fallbackAction)
        assertEquals(ErrorretryHostState.Failed, h.hostState)
    }

    @Test
    fun `file policy is non retryable with reselect file action`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.FILE, 100L))
        assertFalse(h.state.latest.retryable)
        assertEquals("reselect-file", h.state.latest.fallbackAction)
        assertTrue(h.state.latest.backoffMs.isEmpty())
    }

    @Test
    fun `unknown policy is non retryable with manual review action`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.UNKNOWN, 100L))
        assertFalse(h.state.latest.retryable)
        assertEquals("manual-review", h.state.latest.fallbackAction)
        assertEquals(ErrorretryHostState.Failed, h.hostState)
    }

    @Test
    fun `cancel accepted on retryable policy moves to ready`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 100L))
        h.dispatch(ErrorretryEvent.Cancel)
        assertEquals(ErrorretryHostState.Ready, h.hostState)
        assertEquals(1, h.stats.canceledCount)
        assertEquals(1, h.state.history.size)
    }

    @Test
    fun `cancel rejected on non retryable policy`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.FILE, 100L))
        h.dispatch(ErrorretryEvent.Cancel)
        assertEquals(0, h.stats.canceledCount)
        assertEquals(ErrorretryHostState.Failed, h.hostState)
    }

    @Test
    fun `cancel with empty history is rejected`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Cancel)
        assertEquals(0, h.stats.canceledCount)
        assertEquals(ErrorretryHostState.Empty, h.hostState)
    }

    @Test
    fun `reset clears history but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 1L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.FILE, 2L))
        h.dispatch(ErrorretryEvent.Reset)
        assertTrue(h.state.history.isEmpty())
        assertEquals(2, h.stats.plannedTotal)
        assertEquals(1, h.stats.retryableCount)
        assertEquals(1, h.stats.nonRetryableCount)
    }

    @Test
    fun `retryable and non retryable counts split by verdict`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 1L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.PARSE, 2L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.SOURCE_RULE, 3L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.UNKNOWN, 4L))
        assertEquals(2, h.stats.retryableCount)
        assertEquals(2, h.stats.nonRetryableCount)
        assertEquals(4, h.stats.plannedTotal)
    }

    @Test
    fun `backoff entry total accumulates only retryable sequences`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 1L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.PARSE, 2L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.FILE, 3L))
        assertEquals(5, h.stats.backoffEntryTotal)
        assertEquals(1, h.stats.fallbackCount)
    }

    @Test
    fun `consecutive same kind counts repeat`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 1L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 2L))
        assertEquals(1, h.stats.repeatCount)
        assertEquals(2, h.state.history.size)
    }

    @Test
    fun `new plan after cancel leaves degraded again`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 1L))
        h.dispatch(ErrorretryEvent.Cancel)
        h.dispatch(ErrorretryEvent.Plan(RetryKind.PARSE, 2L))
        assertEquals(ErrorretryHostState.Degraded, h.hostState)
        assertEquals(2, h.state.history.size)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 1L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["plannedTotal"])
        assertEquals(1, snap["retryableCount"])
        assertEquals(0, snap["nonRetryableCount"])
        assertEquals(3, snap["backoffEntryTotal"])
        assertEquals(0, snap["fallbackCount"])
        assertEquals(0, snap["canceledCount"])
        assertEquals(0, snap["repeatCount"])
    }

    @Test
    fun `record keeps kind and timestamp`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.UNKNOWN, 777L))
        assertEquals(RetryKind.UNKNOWN, h.state.latest.kind)
        assertEquals(777L, h.state.latest.atMs)
    }

    @Test
    fun `非相邻同类不计重复`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 1L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.FILE, 2L))
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 3L))
        assertEquals(0, h.stats.repeatCount)
        assertEquals(3, h.stats.plannedTotal)
    }

    @Test
    fun `复位后取消被拒且快照键集合完整`() {
        val h = host()
        h.dispatch(ErrorretryEvent.Plan(RetryKind.NETWORK, 1L))
        h.dispatch(ErrorretryEvent.Reset)
        h.dispatch(ErrorretryEvent.Cancel)
        assertEquals(0, h.stats.canceledCount)
        assertEquals(ErrorretryHostState.Empty, h.hostState)
        assertEquals("nothing-to-cancel", h.lastHint)
        assertEquals(7, h.stats.snapshot().size)
    }
}
