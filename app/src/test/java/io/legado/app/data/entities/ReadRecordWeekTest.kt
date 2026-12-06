package io.legado.app.data.entities

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * D20 ⑥ 自然周（周一至周日）与按分钟落账纯逻辑单测。
 * 固定 UTC 口径，避免本地时区跨周边界抖动；纯 JVM，不触 Android / Room。
 */
class ReadRecordWeekTest {

    private val zone = ZoneOffset.UTC

    private fun dayMillis(y: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long =
        LocalDate.of(y, month, day).atStartOfDay(zone).toInstant()
            .plusSeconds((hour * 60 + minute).toLong() * 60)
            .toEpochMilli()

    @Test
    fun `周三归入本周一锚点`() {
        // 2026-12-02 周三；所在自然周周一 = 2026-11-30 00:00 UTC。
        val wednesday = dayMillis(2026, 12, 2, 10, 30)
        val expectedMonday = dayMillis(2026, 11, 30)
        assertEquals(expectedMonday, ReadRecordWeek.weekStartMillis(wednesday, zone))
    }

    @Test
    fun `周日当晚仍归本周，跨零点归下周`() {
        val expectedMonday = dayMillis(2026, 11, 30)
        val sundayNight = dayMillis(2026, 12, 6, 23, 59)
        assertEquals(expectedMonday, ReadRecordWeek.weekStartMillis(sundayNight, zone))

        val nextMonday = dayMillis(2026, 12, 7)
        assertEquals(nextMonday, ReadRecordWeek.weekStartMillis(nextMonday, zone))
    }

    @Test
    fun `周结束边界为下周一零点半开区间`() {
        val monday = dayMillis(2026, 11, 30)
        val nextMonday = dayMillis(2026, 12, 7)
        assertEquals(nextMonday, ReadRecordWeek.weekEndMillis(monday, zone))
    }

    @Test
    fun `周内判定落在半开区间内，锚点未归周判否`() {
        val monday = dayMillis(2026, 11, 30)
        val wednesday = dayMillis(2026, 12, 2, 10, 30)
        val nextMonday = dayMillis(2026, 12, 7)

        assertTrue(ReadRecordWeek.inWeek(monday, monday, zone))
        assertTrue(ReadRecordWeek.inWeek(wednesday, monday, zone))
        assertFalse(ReadRecordWeek.inWeek(nextMonday, monday, zone))
        assertFalse(ReadRecordWeek.inWeek(wednesday, 0L, zone))
    }

    @Test
    fun `分钟落账向下取整，不足一分钟不计`() {
        assertEquals(1L, ReadRecordWeek.minutesFloored(90_000L))
        assertEquals(0L, ReadRecordWeek.minutesFloored(59_999L))
        assertEquals(2L, ReadRecordWeek.minutesFloored(120_000L))
        assertEquals(0L, ReadRecordWeek.minutesFloored(-30_000L))
        assertEquals(3L, ReadRecordWeek.minutesOf(185_000L))
    }

    @Test
    fun `活跃天数按去重日期计数`() {
        assertEquals(0, ReadRecordWeek.activeDays(emptyList(), zone))
        assertEquals(
            1, ReadRecordWeek.activeDays(
                listOf(dayMillis(2026, 12, 1, 8, 0), dayMillis(2026, 12, 1, 21, 0)), zone
            )
        )
        assertEquals(
            2, ReadRecordWeek.activeDays(
                listOf(dayMillis(2026, 12, 1), dayMillis(2026, 12, 2)), zone
            )
        )
    }

    @Test
    fun `周目标达成度夹到零一区间`() {
        assertEquals(0.5f, ReadRecordWeek.weeklyProgress(30, 60), 0.0001f)
        assertEquals(1.0f, ReadRecordWeek.weeklyProgress(90, 60), 0.0001f)
        assertEquals(0f, ReadRecordWeek.weeklyProgress(30, 0))
        assertEquals(0f, ReadRecordWeek.weeklyProgress(-10, 60))
    }

    @Test
    fun `记录回填自然周锚点`() {
        val record = ReadRecord(deviceId = "phone", bookName = "书", author = "作者")
        val wednesday = dayMillis(2026, 12, 2, 10, 30)
        record.assignWeekStart(wednesday, zone)
        assertEquals(dayMillis(2026, 11, 30), record.weekStart)
        assertEquals(0L, ReadRecord(deviceId = "p", bookName = "b").weekStart)
    }
}
