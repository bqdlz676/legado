package io.legado.app.ui2.dailyquote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 每日一句定时计算单测：下一个 08:00 的落点与初始延迟兜底。
 * 固定时区，避免系统时区波动造成用例漂移。
 */
class DailyQuoteScheduleTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun instant(year: Int, month: Int, day: Int, hour: Int, minute: Int): Instant =
        LocalDate.of(year, month, day).atTime(hour, minute).atZone(zone).toInstant()

    @Test
    fun `next trigger stays today before eight`() {
        val next = nextTriggerAt(instant(2026, 12, 17, 7, 30), zone, 8, 0).atZone(zone)
        assertEquals(2026, next.year)
        assertEquals(12, next.monthValue)
        assertEquals(17, next.dayOfMonth)
        assertEquals(8, next.hour)
        assertEquals(0, next.minute)
    }

    @Test
    fun `next trigger rolls to tomorrow after eight`() {
        val next = nextTriggerAt(instant(2026, 12, 17, 8, 1), zone, 8, 0).atZone(zone)
        assertEquals(18, next.dayOfMonth)
        assertEquals(8, next.hour)
    }

    @Test
    fun `exact eight rolls to next day`() {
        val next = nextTriggerAt(instant(2026, 12, 17, 8, 0), zone, 8, 0).atZone(zone)
        assertEquals(18, next.dayOfMonth)
        assertEquals(8, next.hour)
    }

    @Test
    fun `initial delay is never negative`() {
        val delay = initialDelayMillis(Instant.now(), zone, 8, 0)
        assertTrue(delay >= 0L)
    }

    @Test
    fun `initial delay matches next trigger gap`() {
        val now = instant(2026, 12, 17, 7, 30)
        val expected = nextTriggerAt(now, zone, 8, 0).toEpochMilli() - now.toEpochMilli()
        assertEquals(expected, initialDelayMillis(now, zone, 8, 0))
    }
}
