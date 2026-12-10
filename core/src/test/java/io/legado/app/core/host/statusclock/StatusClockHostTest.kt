package io.legado.app.core.host.statusclock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 顶栏时钟单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class StatusClockHostTest {

    private fun host() = StatusClockHost()

    @Test
    fun `twenty four hour midnight renders zero zero`() {
        val h = host()
        val out = h.render(0, hour24 = true, nowMs = 60_000L)
        assertTrue(out is ClockOutcome.Ready)
        val ready = out as ClockOutcome.Ready
        assertEquals("00:00", ready.text)
        assertFalse(ready.crossDay)
        assertEquals(60_000L, ready.nextRefreshMs)
    }

    @Test
    fun `twenty four hour noon renders twelve zero zero`() {
        val h = host()
        val out = h.render(720, hour24 = true, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertEquals("12:00", ready.text)
    }

    @Test
    fun `twenty four hour evening renders twenty three oh five`() {
        val h = host()
        val out = h.render(1385, hour24 = true, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertEquals("23:05", ready.text)
    }

    @Test
    fun `twelve hour midnight shows twelve zero zero`() {
        val h = host()
        val out = h.render(0, hour24 = false, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertEquals("12:00", ready.text)
    }

    @Test
    fun `twelve hour noon shows twelve zero zero`() {
        val h = host()
        val out = h.render(720, hour24 = false, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertEquals("12:00", ready.text)
    }

    @Test
    fun `twelve hour morning six shows zero six zero zero`() {
        val h = host()
        val out = h.render(360, hour24 = false, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertEquals("06:00", ready.text)
    }

    @Test
    fun `twelve hour afternoon one thirty shows oh one thirty`() {
        val h = host()
        val out = h.render(810, hour24 = false, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertEquals("01:30", ready.text)
    }

    @Test
    fun `last minute of day flags cross day`() {
        val h = host()
        val out = h.render(1439, hour24 = true, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertTrue(ready.crossDay)
    }

    @Test
    fun `ordinary minute does not cross day`() {
        val h = host()
        val out = h.render(1438, hour24 = true, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertFalse(ready.crossDay)
    }

    @Test
    fun `next refresh counts remainder to minute boundary`() {
        val h = host()
        val out = h.render(30, hour24 = true, nowMs = 61_000L)
        val ready = out as ClockOutcome.Ready
        assertEquals(59_000L, ready.nextRefreshMs)
    }

    @Test
    fun `next refresh on boundary waits full minute`() {
        val h = host()
        val out = h.render(30, hour24 = true, nowMs = 120_000L)
        val ready = out as ClockOutcome.Ready
        assertEquals(60_000L, ready.nextRefreshMs)
    }

    @Test
    fun `out of range positive minute degrades and clamps`() {
        val h = host()
        val out = h.render(1500, hour24 = true, nowMs = 0L)
        assertTrue(out is ClockOutcome.Degraded)
        val degraded = out as ClockOutcome.Degraded
        assertEquals(1439, degraded.minuteOfDay)
        assertEquals("23:59", degraded.text)
        assertEquals("minute-out-of-range", degraded.note)
    }

    @Test
    fun `negative minute degrades and clamps to zero`() {
        val h = host()
        val out = h.render(-10, hour24 = false, nowMs = 0L)
        val degraded = out as ClockOutcome.Degraded
        assertEquals(0, degraded.minuteOfDay)
        // 12 小时制 0 点归 12 点（KDoc:7、toHour12 87-89）：clamped=0 时小时显示 12，text="12:00"。
        assertEquals("12:00", degraded.text)
    }

    @Test
    fun `negative now ms fails`() {
        val h = host()
        val out = h.render(0, hour24 = true, nowMs = -1L)
        assertTrue(out is ClockOutcome.Failed)
        val failed = out as ClockOutcome.Failed
        assertEquals("clock.now-negative", failed.errorKey)
    }

    @Test
    fun `missing reports empty descriptor`() {
        val h = host()
        val out = h.missing()
        assertTrue(out is ClockOutcome.Empty)
        val empty = out as ClockOutcome.Empty
        assertEquals("clock.time-missing", empty.reasonKey)
        assertTrue(empty.suggestion.isNotBlank())
    }

    @Test
    fun `twelve hour evening six shows zero six zero zero`() {
        val h = host()
        val out = h.render(1080, hour24 = false, nowMs = 0L)
        val ready = out as ClockOutcome.Ready
        assertEquals("06:00", ready.text)
        assertFalse(ready.hour24)
    }

    @Test
    fun `stats count ready degraded empty failed`() {
        val h = host()
        h.render(10, hour24 = true, nowMs = 0L)
        h.render(2000, hour24 = true, nowMs = 0L)
        h.missing()
        h.render(10, hour24 = true, nowMs = -5L)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(1, h.stats.failedCount)
        assertEquals(1, h.stats.clampedCount)
    }
}
