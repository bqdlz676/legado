package io.legado.app.core.notifyqueue

import io.legado.app.core.notifyqueue.throttle.MergeWindow
import io.legado.app.core.notifyqueue.throttle.SuppressReason
import io.legado.app.core.notifyqueue.throttle.ThrottleDecision
import io.legado.app.core.notifyqueue.throttle.ThrottleEvent
import io.legado.app.core.notifyqueue.throttle.ThrottleGuard
import io.legado.app.core.notifyqueue.throttle.ThrottleReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * notifyqueue/throttle 单测（纯 JVM，只用 org.junit）。
 * 覆盖：同型合并束计数与最新时间戳、静默抑制、跨夜静默、跨日计数重置、
 * 超上限抑制、空输入留痕、非法事件拒绝、窗口 ≤0 拒绝、时段非法拒绝、束内键保留。
 */
class ThrottleGateTest {

    private val dayMs: Long = 24L * 60L * 60_000L
    private val noonMs: Long = 1000L * dayMs + 720L * 60_000L // 12:00，默认静默段外
    private val nightMs: Long = 1000L * dayMs + 0L // 00:00，跨夜静默段内
    private val dawnMs: Long = 1000L * dayMs + 400L * 60_000L // 06:40，跨夜静默段内
    private val today: Long = noonMs / dayMs

    private fun event(type: String, key: String, issuedMs: Long, summary: String = "") =
        ThrottleEvent(type = type, key = key, issuedMs = issuedMs, summary = summary)

    @Test
    fun `同型窗内合并成一束`() {
        val events = listOf(
            event("update", "k1", noonMs - 60_000L),
            event("update", "k2", noonMs - 30_000L),
        )
        val decided = ThrottleGuard.decide(events, noonMs) as ThrottleDecision.Decided
        assertEquals(1, decided.send.size)
        assertEquals(2, decided.send.first().mergedCount)
        assertEquals(noonMs - 30_000L, decided.send.first().latestIssuedMs)
        assertTrue(decided.trace.any { it.reason == ThrottleReason.MERGED })
    }

    @Test
    fun `窗外事件另立新束`() {
        val events = listOf(
            event("update", "k1", noonMs - 10 * 60_000L),
            event("update", "k2", noonMs - 2 * 60_000L),
        )
        val decided = ThrottleGuard.decide(events, noonMs, mergeWindowMs = 5 * 60_000L) as ThrottleDecision.Decided
        assertEquals(2, decided.send.size)
    }

    @Test
    fun `静默时段全部抑制`() {
        val events = listOf(
            event("update", "k1", nightMs - 60_000L),
            event("update", "k2", nightMs - 30_000L),
        )
        val decided = ThrottleGuard.decide(events, nightMs) as ThrottleDecision.Decided
        assertTrue(decided.send.isEmpty())
        assertEquals(1, decided.suppressed.size)
        assertEquals(SuppressReason.QUIET_HOURS, decided.suppressed.first().reason)
        assertTrue(decided.trace.any { it.reason == ThrottleReason.SUPPRESSED_QUIET })
    }

    @Test
    fun `跨夜静默清晨仍抑制`() {
        val events = listOf(event("goal", "k1", dawnMs - 60_000L))
        val decided = ThrottleGuard.decide(events, dawnMs) as ThrottleDecision.Decided
        assertTrue(decided.send.isEmpty())
        assertEquals(1, decided.suppressed.size)
        assertEquals(SuppressReason.QUIET_HOURS, decided.suppressed.first().reason)
    }

    @Test
    fun `跨日计数重置并留痕`() {
        val events = listOf(event("update", "k1", noonMs - 60_000L))
        val decided = ThrottleGuard.decide(
            events,
            noonMs,
            pendingCount = 5,
            pendingDay = today - 1,
            dailyCap = 8,
        ) as ThrottleDecision.Decided
        assertTrue(decided.dayReset)
        assertEquals(1, decided.pendingAfterReset)
        assertTrue(decided.trace.any { it.reason == ThrottleReason.DAY_RESET })
    }

    @Test
    fun `未跨日沿用待发计数`() {
        val events = listOf(event("update", "k1", noonMs - 60_000L))
        val decided = ThrottleGuard.decide(
            events,
            noonMs,
            pendingCount = 5,
            pendingDay = today,
            dailyCap = 8,
        ) as ThrottleDecision.Decided
        assertFalse(decided.dayReset)
        assertEquals(6, decided.pendingAfterReset)
    }

    @Test
    fun `超日上限抑制余量束`() {
        val events = listOf(
            event("update", "k1", noonMs - 60_000L),
            event("recommend", "k2", noonMs - 50_000L),
        )
        val decided = ThrottleGuard.decide(events, noonMs, dailyCap = 1) as ThrottleDecision.Decided
        assertEquals(1, decided.send.size)
        assertEquals(1, decided.suppressed.size)
        assertEquals(SuppressReason.OVER_CAP, decided.suppressed.first().reason)
        assertTrue(decided.trace.any { it.reason == ThrottleReason.SUPPRESSED_CAP })
    }

    @Test
    fun `空输入留痕空输入原因`() {
        val decided = ThrottleGuard.decide(emptyList(), noonMs)
        assertTrue(decided is ThrottleDecision.EmptyInput)
        val empty = decided as ThrottleDecision.EmptyInput
        assertEquals(ThrottleReason.EMPTY_INPUT, empty.trace.first().reason)
    }

    @Test
    fun `空白类型整版拒绝`() {
        val decided = ThrottleGuard.decide(
            listOf(event("  ", "k1", noonMs - 60_000L)),
            noonMs,
        )
        assertTrue(decided is ThrottleDecision.InvalidEvent)
    }

    @Test
    fun `事件倒流整版拒绝`() {
        val decided = ThrottleGuard.decide(
            listOf(event("update", "k1", noonMs + 60_000L)),
            noonMs,
        )
        assertTrue(decided is ThrottleDecision.InvalidEvent)
    }

    @Test
    fun `负合并窗整版拒绝`() {
        val decided = ThrottleGuard.decide(
            listOf(event("update", "k1", noonMs - 60_000L)),
            noonMs,
            mergeWindowMs = -1L,
        )
        assertTrue(decided is ThrottleDecision.InvalidWindow)
    }

    @Test
    fun `静默起止相等整版拒绝`() {
        val decided = ThrottleGuard.decide(
            listOf(event("update", "k1", noonMs - 60_000L)),
            noonMs,
            quietStartMinute = 720,
            quietEndMinute = 720,
        )
        assertTrue(decided is ThrottleDecision.InvalidQuiet)
    }

    @Test
    fun `束内键明细完整保留`() {
        val events = listOf(
            event("update", "k1", noonMs - 60_000L),
            event("update", "k2", noonMs - 30_000L),
        )
        val bundle = MergeWindow.merge(events, 5 * 60_000L).first()
        assertEquals(listOf("k1", "k2"), bundle.keys)
        assertEquals("update", bundle.type)
    }

    @Test
    fun `零窗每条自成一束`() {
        val events = listOf(
            event("update", "k1", noonMs - 60_000L),
            event("update", "k2", noonMs - 30_000L),
        )
        val decided = ThrottleGuard.decide(events, noonMs, mergeWindowMs = 0L) as ThrottleDecision.Decided
        assertEquals(2, decided.send.size)
        assertTrue(decided.send.all { it.mergedCount == 1 })
    }
}
