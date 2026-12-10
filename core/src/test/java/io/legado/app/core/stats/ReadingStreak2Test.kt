package io.legado.app.core.stats

import io.legado.app.core.stats.ReadingStreak2.ReadInterval
import io.legado.app.core.stats.ReadingStreak2.StreakOutcome2.Empty
import io.legado.app.core.stats.ReadingStreak2.StreakOutcome2.Invalid
import io.legado.app.core.stats.ReadingStreak2.StreakOutcome2.Valid
import io.legado.app.core.stats.ReadingStreak2.WeekBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * [ReadingStreak2] FU-262 自然周阅读计时纯函数单测（纯 JVM，只用 org.junit + java.time 夹具）。
 *
 * 断言回源生产件 KDoc 口径：周一 00:00 自然周、跨周区间先按日切分再归周（禁整段计入）、
 * 周分钟数折算两位小数、连续周串按周锚点差 7 天计、空表 / 非法入参分态返回。每条用例标注
 * 「改坏哪条生产规则会让它红」。编译与执行留待云端 CI，本文件不本地跑。
 */
class ReadingStreak2Test {

    private companion object {
        /** UTC+8 偏移分钟数。 */
        const val PLUS_EIGHT: Int = 480
    }

    /** 按本地墙钟时刻与偏移构造纪元毫秒；时刻由 java.time 推导，保证确定性。 */
    private fun epoch(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
        offsetMinutes: Int = PLUS_EIGHT,
    ): Long = ZonedDateTime
        .of(year, month, day, hour, minute, second, 0, ZoneOffset.ofTotalSeconds(offsetMinutes * 60))
        .toInstant()
        .toEpochMilli()

    /** 取有效结论；非 Valid 直接失败。 */
    private fun valid(intervals: List<ReadInterval>, offset: Int = PLUS_EIGHT, weekStart: Int = 0):
        Triple<List<WeekBucket>, Int, Int> {
        return when (val outcome = ReadingStreak2.tally(intervals, offset, weekStart)) {
            is Valid -> Triple(outcome.weeks, outcome.currentStreakWeeks, outcome.longestStreakWeeks)
            is Empty, is Invalid -> error("期望 Valid，实得 $outcome")
        }
    }

    // ---- 正例 3 ----

    /** 正例 1：单周内一段 30 分钟；一桶 30.0 分钟，当前 / 最长连续周均为 1。 */
    @Test
    fun `单周单段计三十分钟`() {
        val intervals = listOf(
            ReadInterval(epoch(2026, 3, 21, 10, 0), epoch(2026, 3, 21, 10, 30)),
        )
        val (weeks, current, longest) = valid(intervals)
        assertEquals(1, weeks.size)
        assertEquals(30.0, weeks.first().totalMinutes, 1e-9)
        assertEquals("2026-03-16", weeks.first().weekLabel)
        assertEquals(true, weeks.first().checkIn)
        assertEquals(1, current)
        assertEquals(1, longest)
    }

    /** 正例 2：连续两周各一段 20 分钟；两桶升序，当前 / 最长连续周均为 2。 */
    @Test
    fun `连续两周各读二十分钟`() {
        val intervals = listOf(
            ReadInterval(epoch(2026, 3, 21, 10, 0), epoch(2026, 3, 21, 10, 20)),
            ReadInterval(epoch(2026, 3, 28, 10, 0), epoch(2026, 3, 28, 10, 20)),
        )
        val (weeks, current, longest) = valid(intervals)
        assertEquals(listOf("2026-03-16", "2026-03-23"), weeks.map { it.weekLabel })
        assertTrue(weeks.all { it.totalMinutes == 20.0 })
        assertEquals(2, current)
        assertEquals(2, longest)
    }

    /** 正例 3：跨周区间（周日深夜 → 周一凌晨）按日切分，两半各归相邻两周，不整段计入。 */
    @Test
    fun `跨周区间按日切段归两周`() {
        val intervals = listOf(
            ReadInterval(epoch(2026, 3, 22, 23, 30), epoch(2026, 3, 23, 0, 30)),
        )
        val (weeks, current, longest) = valid(intervals)
        assertEquals(listOf("2026-03-16", "2026-03-23"), weeks.map { it.weekLabel })
        assertTrue(weeks.all { it.totalMinutes == 30.0 })
        assertEquals(2, current)
        assertEquals(2, longest)
    }

    // ---- 边界 2 ----

    /** 边界 1：跨月跨年区间落在同一自然周（2025-12-31 → 2026-01-01）；切段后仍归一桶 120 分钟。 */
    @Test
    fun `跨年月同日周归一桶`() {
        val intervals = listOf(
            ReadInterval(epoch(2025, 12, 31, 23, 0), epoch(2026, 1, 1, 1, 0)),
        )
        val (weeks, current, longest) = valid(intervals)
        assertEquals(1, weeks.size)
        assertEquals("2025-12-29", weeks.first().weekLabel)
        assertEquals(120.0, weeks.first().totalMinutes, 1e-9)
        assertEquals(1, current)
        assertEquals(1, longest)
    }

    /** 边界 2：闰年 2/29 当日一段 60 分钟；周锚点为该周周一 2024-02-26。 */
    @Test
    fun `闰年二月廿九可归周`() {
        val intervals = listOf(
            ReadInterval(epoch(2024, 2, 29, 12, 0), epoch(2024, 2, 29, 13, 0)),
        )
        val (weeks, current, longest) = valid(intervals)
        assertEquals(1, weeks.size)
        assertEquals("2024-02-26", weeks.first().weekLabel)
        assertEquals(60.0, weeks.first().totalMinutes, 1e-9)
        assertEquals(1, current)
        assertEquals(1, longest)
    }

    // ---- 反例 1 ----

    /** 反例：区间倒置、偏移越界、周起始越界、空表分别落 Invalid / Empty，不静默兜底。 */
    @Test
    fun `非法入参分态拒绝`() {
        val reversed = listOf(ReadInterval(epoch(2026, 3, 21, 11, 0), epoch(2026, 3, 21, 10, 0)))
        assertEquals(true, ReadingStreak2.tally(reversed, PLUS_EIGHT) is Invalid)

        val badOffset = listOf(ReadInterval(epoch(2026, 3, 21, 10, 0), epoch(2026, 3, 21, 10, 30)))
        assertEquals(true, ReadingStreak2.tally(badOffset, 999) is Invalid)
        assertEquals(true, ReadingStreak2.tally(badOffset, PLUS_EIGHT, weekStart = 7) is Invalid)

        assertEquals(true, ReadingStreak2.tally(emptyList(), PLUS_EIGHT) is Empty)
    }
}
