package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.ReadRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 计时 → ReadRecord 周锚点桥接纯逻辑单测（patch218）：固定 UTC 口径，不触 DAO / Room。
 */
class InkReadRecordBridgeTest {

    private val zone = ZoneOffset.UTC

    private fun millis(y: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): Long =
        LocalDate.of(y, month, day).atStartOfDay(zone).toInstant()
            .plusSeconds((hour * 60 + minute).toLong() * 60)
            .toEpochMilli()

    /** 2026-12-07（周一）10:00:00 UTC。 */
    private val mondayMorning = millis(2026, 12, 7, 10, 0)
    private val weekOneMonday = millis(2026, 12, 7)
    private val weekTwoMonday = millis(2026, 12, 14)

    private fun record(weekStart: Long = 0L, readTime: Long = 1_000L) = ReadRecord(
        deviceId = "device-test",
        bookName = "测试书",
        author = "测试作者",
        readTime = readTime,
        lastRead = 0L,
        weekStart = weekStart,
    )

    @Test
    fun `未归周记录入账回填本周一锚点并累加时长`() {
        val updated = InkReadRecordBridge.accrue(
            record = record(),
            elapsedMs = 120_000L,
            nowMs = mondayMorning,
            zone = zone,
        )
        assertEquals(weekOneMonday, updated.weekStart)
        // 旧落账口径（ReadBook.kt:883、ReadRecord.kt:90）：readTime 按原始毫秒累加，负时长夹 0；
        // 1_000 + 120_000 = 121_000。周锚点复用 ReadRecordWeek.weekStartMillis（周一 00:00，半开周）。
        assertEquals(121_000L, updated.readTime)
        assertEquals(mondayMorning, updated.lastRead)
    }

    @Test
    fun `本周内入账保留原锚点`() {
        val sameWeekLater = millis(2026, 12, 7, 18, 30)
        val updated = InkReadRecordBridge.accrue(
            record = record(weekStart = weekOneMonday),
            elapsedMs = 60_000L,
            nowMs = sameWeekLater,
            zone = zone,
        )
        assertEquals(weekOneMonday, updated.weekStart)
        assertEquals(61_000L, updated.readTime)
        assertEquals(sameWeekLater, updated.lastRead)
    }

    @Test
    fun `跨周入账重算本周锚点`() {
        val weekTwoMorning = millis(2026, 12, 15, 9, 0)
        val updated = InkReadRecordBridge.accrue(
            record = record(weekStart = weekOneMonday),
            elapsedMs = 90_000L,
            nowMs = weekTwoMorning,
            zone = zone,
        )
        assertEquals(weekTwoMonday, updated.weekStart)
        assertEquals(91_000L, updated.readTime)
    }

    @Test
    fun `负时长夹零不增加时长`() {
        val updated = InkReadRecordBridge.accrue(
            record = record(readTime = 1_000L),
            elapsedMs = -5_000L,
            nowMs = mondayMorning,
            zone = zone,
        )
        assertEquals(1_000L, updated.readTime)
        assertEquals(weekOneMonday, updated.weekStart)
        assertEquals(mondayMorning, updated.lastRead)
    }

    @Test
    fun `锚点现行判定未归周否本周内真跨周否`() {
        assertFalse(InkReadRecordBridge.anchorCurrent(record(weekStart = 0L), mondayMorning, zone))
        assertTrue(
            InkReadRecordBridge.anchorCurrent(
                record(weekStart = weekOneMonday),
                mondayMorning,
                zone,
            ),
        )
        assertFalse(
            InkReadRecordBridge.anchorCurrent(
                record(weekStart = weekOneMonday),
                weekTwoMonday,
                zone,
            ),
        )
    }

    @Test
    fun `分钟取整复用既有周历口径不足一分钟不计`() {
        assertEquals(1L, InkReadRecordBridge.minutesOf(90_000L))
        assertEquals(0L, InkReadRecordBridge.minutesOf(30_000L))
        assertEquals(0L, InkReadRecordBridge.minutesOf(-5_000L))
        assertEquals(2L, InkReadRecordBridge.minutesOf(150_000L))
    }
}
