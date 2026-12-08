package io.legado.app.core.habit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * [ReadingStreak] 阅读计时（自然周）单测（纯 JVM，只用 org.junit；不跑编译、不接渲染层）。
 *
 * 断言回源生产件 KDoc 口径：周起点周一 00:00 本地；跨周/跨日按日切分再归周；
 * endMs<=startMs 丢弃并计数；当前连续自 nowMs 所在周向前；零数据全零。
 * 分钟数与周起点为精确断言。每条用例标注「改坏哪条规则会让它红」。
 */
class ReadingStreakTest {

    private val shanghai = "Asia/Shanghai"

    /** 本地日期时刻 → epoch 毫秒（指定时区）。 */
    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int, zone: String): Long =
        LocalDateTime.of(year, month, day, hour, minute)
            .atZone(ZoneId.of(zone)).toInstant().toEpochMilli()

    /** 某日期所在周的周一 00:00 → epoch 毫秒（指定时区）。 */
    private fun mondayMs(year: Int, month: Int, day: Int, zone: String): Long =
        LocalDate.of(year, month, day)
            .with(java.time.DayOfWeek.MONDAY)
            .atStartOfDay(ZoneId.of(zone)).toInstant().toEpochMilli()

    /** 正例 1：单周单段，整分钟计入当周；连续均为 1，丢弃 0。 */
    @Test
    fun `单周单段精确计入当周`() {
        val intervals = listOf(
            Interval(at(2024, 12, 30, 10, 0, shanghai), at(2024, 12, 30, 10, 30, shanghai)),
        )
        val result = ReadingStreak.compute(intervals, shanghai, at(2024, 12, 30, 12, 0, shanghai))

        assertEquals(1, result.weeks.size)
        assertEquals(mondayMs(2024, 12, 30, shanghai), result.weeks[0].weekStartMs)
        assertEquals(30, result.weeks[0].minutes)
        assertEquals(1, result.currentStreak)
        assertEquals(1, result.longestStreak)
        assertEquals(0, result.droppedIntervals)
    }

    /** 正例 2：跨周区间按日切分，周日片段与周一片段各归各周，禁整段计入。 */
    @Test
    fun `跨周区间按日切分两段各归周`() {
        val intervals = listOf(
            Interval(at(2025, 1, 5, 23, 30, shanghai), at(2025, 1, 6, 0, 10, shanghai)),
        )
        val result = ReadingStreak.compute(intervals, shanghai, at(2025, 1, 6, 12, 0, shanghai))

        assertEquals(2, result.weeks.size)
        val first = result.weeks[0]
        val second = result.weeks[1]
        assertEquals(mondayMs(2024, 12, 30, shanghai), first.weekStartMs)
        assertEquals(30, first.minutes)
        assertEquals(mondayMs(2025, 1, 6, shanghai), second.weekStartMs)
        assertEquals(10, second.minutes)
        assertEquals(2, result.currentStreak)
        assertEquals(2, result.longestStreak)
        assertEquals(0, result.droppedIntervals)
    }

    /** 边界 1：跨年周（2024-12-30 周一跨到 2025-01-05 周日）整周归同一周。 */
    @Test
    fun `跨年周整周归入同一周起点`() {
        val intervals = listOf(
            Interval(at(2024, 12, 30, 0, 0, shanghai), at(2025, 1, 5, 0, 0, shanghai)),
        )
        val result = ReadingStreak.compute(intervals, shanghai, at(2025, 1, 5, 12, 0, shanghai))

        assertEquals(1, result.weeks.size)
        assertEquals(mondayMs(2024, 12, 30, shanghai), result.weeks[0].weekStartMs)
        assertEquals(7 * 24 * 60, result.weeks[0].minutes)
        assertEquals(1, result.currentStreak)
        assertEquals(1, result.longestStreak)
    }

    /** 边界 2：时区边界——同一时刻 UTC 落周日、+08:00 落周一，周起点不同。 */
    @Test
    fun `同一时刻UTC与东八区落入不同周`() {
        val instantMs = LocalDateTime.of(2024, 12, 29, 23, 30)
            .toInstant(ZoneOffset.UTC).toEpochMilli()
        val intervals = listOf(Interval(instantMs, instantMs + 10 * 60_000L))

        val utc = ReadingStreak.compute(intervals, "UTC", instantMs)
        val east = ReadingStreak.compute(intervals, "+08:00", instantMs)

        assertEquals(mondayMs(2024, 12, 23, "UTC"), utc.weeks[0].weekStartMs)
        assertEquals(mondayMs(2024, 12, 30, "+08:00"), east.weeks[0].weekStartMs)
        assertNotEquals(utc.weeks[0].weekStartMs, east.weeks[0].weekStartMs)
    }

    /** 反例：endMs<=startMs 的非法区间丢弃并计数，合法区间照常统计。 */
    @Test
    fun `非法区间丢弃并计数合法区间照常`() {
        val intervals = listOf(
            Interval(100, 100),
            Interval(200, 100),
            Interval(at(2024, 12, 30, 10, 0, shanghai), at(2024, 12, 30, 10, 30, shanghai)),
        )
        val result = ReadingStreak.compute(intervals, shanghai, at(2024, 12, 30, 12, 0, shanghai))

        assertEquals(2, result.droppedIntervals)
        assertEquals(1, result.weeks.size)
        assertEquals(30, result.weeks[0].minutes)
    }

    /** 边界 4：不足 1 分钟的片段按整分钟向下取整记 0，不产生周记录。 */
    @Test
    fun `sub minute interval counts as zero minutes`() {
        // 红点：不足一分钟按零头计时或四舍五入，空周记录被误计入当周。
        val start = at(2024, 12, 30, 10, 0, shanghai)
        val intervals = listOf(Interval(start, start + 40_000L))
        val result = ReadingStreak.compute(intervals, shanghai, at(2024, 12, 30, 12, 0, shanghai))
        assertEquals(0, result.weeks.size)
        assertEquals(0, result.droppedIntervals)
    }

    /** 边界 3：零数据——周表空，连续与丢弃全为 0。 */
    @Test
    fun `零数据返回全零结果`() {
        val result = ReadingStreak.compute(emptyList(), "UTC", 0L)
        assertEquals(0, result.weeks.size)
        assertEquals(0, result.currentStreak)
        assertEquals(0, result.longestStreak)
        assertEquals(0, result.droppedIntervals)
    }

    /** 正例 3：中间断一周，当前连续与最长连续都只算单周。 */
    @Test
    fun `缺口周打断连续串`() {
        val intervals = listOf(
            Interval(at(2024, 12, 30, 10, 0, shanghai), at(2024, 12, 30, 10, 30, shanghai)),
            Interval(at(2025, 1, 13, 10, 0, shanghai), at(2025, 1, 13, 10, 30, shanghai)),
        )
        val result = ReadingStreak.compute(intervals, shanghai, at(2025, 1, 13, 12, 0, shanghai))

        assertEquals(2, result.weeks.size)
        assertEquals(1, result.currentStreak)
        assertEquals(1, result.longestStreak)
        assertEquals(0, result.droppedIntervals)
    }
}
