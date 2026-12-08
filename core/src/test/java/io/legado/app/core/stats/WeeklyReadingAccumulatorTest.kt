package io.legado.app.core.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

/**
 * 阅读周累计纯函数单测：锁定周一 00:00 / 周日 23:59:59 边界、跨年周归属、正负时区平移、
 * 多记录求和、缺记录补零、空记录、入参非法、时长异常、区间倒置、同周重复记录去重与确定性。
 * 纯 JVM，无 android / ui 依赖；单测只写不跑，编译留待云端 CI。
 */
class WeeklyReadingAccumulatorTest {

    private companion object {
        /** UTC+8 偏移分钟数，用于正时区用例。 */
        const val PLUS_EIGHT: Int = 480

        /** UTC-5 偏移分钟数，用于负时区用例。 */
        const val MINUS_FIVE: Int = -300
    }

    /** 按本地墙钟时刻与偏移构造纪元毫秒；时刻由 java.time 推导，保证确定性。 */
    private fun epoch(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int,
        offsetMinutes: Int,
    ): Long = ZonedDateTime
        .of(year, month, day, hour, minute, second, 0, ZoneOffset.ofTotalSeconds(offsetMinutes * 60))
        .toInstant()
        .toEpochMilli()

    /** 构造一条默认合法记录，时长与时刻按需覆盖。 */
    private fun record(
        id: String,
        recordedAt: Long,
        durationMs: Long,
        offsetMinutes: Int = 0,
    ) = ReadRecord(
        id = id,
        recordedAtEpochMs = recordedAt,
        durationMs = durationMs,
        zoneOffsetMinutes = offsetMinutes,
    )

    /** 取累计成功分支；非 [WeeklyAccumulation.Accumulated] 直接失败。 */
    private fun asAccumulated(result: WeeklyAccumulation): WeeklyAccumulation.Accumulated =
        when (result) {
            is WeeklyAccumulation.Accumulated -> result
            else -> error("期望 Accumulated 分支，实际：${result::class.simpleName}")
        }

    /** 取入参非法分支；非 [WeeklyAccumulation.InvalidInput] 直接失败。 */
    private fun asInvalidInput(result: WeeklyAccumulation): WeeklyAccumulation.InvalidInput =
        when (result) {
            is WeeklyAccumulation.InvalidInput -> result
            else -> error("期望 InvalidInput 分支，实际：${result::class.simpleName}")
        }

    @Test
    fun mondayMidnightBelongsToItsOwnWeek() {
        // 2026-03-02 周一 00:00:00 UTC：周起点就是该时刻本身。
        val monday = epoch(2026, 3, 2, 0, 0, 0, 0)
        assertEquals(monday, WeeklyReadingAccumulator.weekStartFor(monday, 0))
        assertEquals("2026-W10", WeeklyReadingAccumulator.weekKeyFor(monday, 0))
    }

    @Test
    fun sundayLateNightBelongsToSameWeekAsMonday() {
        // 同一周内：周一 00:00 与周日 23:59:59 必须归到同一个周键。
        val monday = epoch(2026, 3, 2, 0, 0, 0, 0)
        val sundayNight = epoch(2026, 3, 8, 23, 59, 59, 0)
        assertEquals(
            WeeklyReadingAccumulator.weekKeyFor(monday, 0),
            WeeklyReadingAccumulator.weekKeyFor(sundayNight, 0),
        )
        assertEquals(
            WeeklyReadingAccumulator.weekStartFor(monday, 0),
            WeeklyReadingAccumulator.weekStartFor(sundayNight, 0),
        )
    }

    @Test
    fun crossYearMondayLabeledByIsoWeekYear() {
        // 规格示例：2025-12-29 周一属 2026-W01，跨年周以周一所在 ISO 周归属年为准。
        val crossYearMonday = epoch(2025, 12, 29, 0, 0, 0, 0)
        assertEquals("2026-W01", WeeklyReadingAccumulator.weekKeyFor(crossYearMonday, 0))
    }

    @Test
    fun crossYearSundayStillBelongsToW01() {
        // 2026-01-04 周日仍是 2026-W01，不能按日历年拆回 2025。
        val sunday = epoch(2026, 1, 4, 23, 59, 59, 0)
        assertEquals("2026-W01", WeeklyReadingAccumulator.weekKeyFor(sunday, 0))
    }

    @Test
    fun positiveOffsetShiftsLocalWeekBoundary() {
        // UTC+8：本地周一 00:30 对应 UTC 周日 16:30；周起点为本地周一 00:00（UTC 周日 16:00）。
        val localMondayMorning = epoch(2026, 3, 2, 0, 30, 0, PLUS_EIGHT)
        val expectedWeekStart = epoch(2026, 3, 1, 16, 0, 0, 0)
        assertEquals(expectedWeekStart, WeeklyReadingAccumulator.weekStartFor(localMondayMorning, PLUS_EIGHT))
        assertEquals("2026-W10", WeeklyReadingAccumulator.weekKeyFor(localMondayMorning, PLUS_EIGHT))
    }

    @Test
    fun negativeOffsetShiftsLocalWeekBoundary() {
        // UTC-5：本地周一 00:30 对应 UTC 05:30；周起点为本地周一 00:00（UTC 05:00）。
        val localMondayMorning = epoch(2026, 3, 2, 0, 30, 0, MINUS_FIVE)
        val expectedWeekStart = epoch(2026, 3, 2, 5, 0, 0, 0)
        assertEquals(expectedWeekStart, WeeklyReadingAccumulator.weekStartFor(localMondayMorning, MINUS_FIVE))
        assertEquals("2026-W10", WeeklyReadingAccumulator.weekKeyFor(localMondayMorning, MINUS_FIVE))
    }

    @Test
    fun multipleRecordsSameWeekAreSummed() {
        val first = record("r1", epoch(2026, 3, 2, 8, 0, 0, 0), 120_000L)
        val second = record("r2", epoch(2026, 3, 5, 21, 30, 0, 0), 240_000L)
        val result = asAccumulated(
            WeeklyReadingAccumulator.accumulate(
                listOf(first, second),
                epoch(2026, 3, 2, 0, 0, 0, 0),
                epoch(2026, 3, 8, 23, 59, 59, 0),
            ),
        )
        assertEquals(1, result.weeks.size)
        assertEquals(360_000L, result.weeks.first().totalDurationMs)
        assertEquals(listOf("r1", "r2"), result.weeks.first().sourceRecordIds)
        assertEquals(false, result.weeks.first().isBackfilled)
    }

    @Test
    fun missingWeekIsBackfilledWithZero() {
        // 区间跨 W10、W11 两周；只有 W10 有记录，W11 必须补零成行且显式标记。
        val recordInW10 = record("r1", epoch(2026, 3, 2, 8, 0, 0, 0), 120_000L)
        val result = asAccumulated(
            WeeklyReadingAccumulator.accumulate(
                listOf(recordInW10),
                epoch(2026, 3, 2, 0, 0, 0, 0),
                epoch(2026, 3, 9, 0, 0, 0, 0),
            ),
        )
        assertEquals(2, result.weeks.size)
        assertEquals("2026-W10", result.weeks[0].weekKey)
        assertEquals(120_000L, result.weeks[0].totalDurationMs)
        assertEquals(false, result.weeks[0].isBackfilled)
        assertEquals("2026-W11", result.weeks[1].weekKey)
        assertEquals(0L, result.weeks[1].totalDurationMs)
        assertEquals(true, result.weeks[1].isBackfilled)
    }

    @Test
    fun emptyRecordListReturnsNoRecords() {
        val result = WeeklyReadingAccumulator.accumulate(
            emptyList(),
            epoch(2026, 3, 2, 0, 0, 0, 0),
            epoch(2026, 3, 9, 0, 0, 0, 0),
        )
        assertEquals(true, result is WeeklyAccumulation.NoRecords)
    }

    @Test
    fun negativeRecordedTimeIsInvalidInput() {
        val bad = record("r1", -1L, 1_000L)
        val result = WeeklyReadingAccumulator.accumulate(
            listOf(bad),
            epoch(2026, 3, 2, 0, 0, 0, 0),
            epoch(2026, 3, 9, 0, 0, 0, 0),
        )
        val invalid = asInvalidInput(result)
        assertEquals("r1", invalid.recordId)
        assertEquals(WeeklyReadingAccumulator.REASON_NEGATIVE_TIME, invalid.reason)
    }

    @Test
    fun offsetAboveUpperBoundIsInvalidInput() {
        val bad = record("r2", epoch(2026, 3, 2, 8, 0, 0, 0), 1_000L, offsetMinutes = 841)
        val result = WeeklyReadingAccumulator.accumulate(
            listOf(bad),
            epoch(2026, 3, 2, 0, 0, 0, 0),
            epoch(2026, 3, 9, 0, 0, 0, 0),
        )
        assertEquals(WeeklyAccumulation.InvalidInput::class, result::class)
    }

    @Test
    fun offsetBelowLowerBoundIsInvalidInput() {
        val bad = record("r3", epoch(2026, 3, 2, 8, 0, 0, 0), 1_000L, offsetMinutes = -721)
        val result = WeeklyReadingAccumulator.accumulate(
            listOf(bad),
            epoch(2026, 3, 2, 0, 0, 0, 0),
            epoch(2026, 3, 9, 0, 0, 0, 0),
        )
        assertEquals(WeeklyAccumulation.InvalidInput::class, result::class)
    }

    @Test
    fun nonPositiveDurationIsTracedAndExcluded() {
        val zeroDuration = record("r1", epoch(2026, 3, 2, 8, 0, 0, 0), 0L)
        val result = asAccumulated(
            WeeklyReadingAccumulator.accumulate(
                listOf(zeroDuration),
                epoch(2026, 3, 2, 0, 0, 0, 0),
                epoch(2026, 3, 9, 0, 0, 0, 0),
            ),
        )
        assertEquals(1, result.abnormalRecords.size)
        assertEquals("r1", result.abnormalRecords.first().recordId)
        assertEquals(WeeklyReadingAccumulator.REASON_DURATION_NON_POSITIVE, result.abnormalRecords.first().reason)
        assertEquals(0L, result.weeks.first().totalDurationMs)
    }

    @Test
    fun durationOverOneDayIsTracedAndExcluded() {
        val overflow = record("r2", epoch(2026, 3, 2, 8, 0, 0, 0), 86_400_001L)
        val result = asAccumulated(
            WeeklyReadingAccumulator.accumulate(
                listOf(overflow),
                epoch(2026, 3, 2, 0, 0, 0, 0),
                epoch(2026, 3, 9, 0, 0, 0, 0),
            ),
        )
        assertEquals(1, result.abnormalRecords.size)
        assertEquals(WeeklyReadingAccumulator.REASON_DURATION_OVERFLOW, result.abnormalRecords.first().reason)
        assertEquals(true, result.weeks.first().isBackfilled)
    }

    @Test
    fun invertedRangeReturnsInvalidRange() {
        val valid = record("r1", epoch(2026, 3, 2, 8, 0, 0, 0), 1_000L)
        val result = WeeklyReadingAccumulator.accumulate(
            listOf(valid),
            epoch(2026, 3, 9, 0, 0, 0, 0),
            epoch(2026, 3, 2, 0, 0, 0, 0),
        )
        assertEquals(true, result is WeeklyAccumulation.InvalidRange)
        val invalid = result as WeeklyAccumulation.InvalidRange
        assertEquals(epoch(2026, 3, 9, 0, 0, 0, 0), invalid.requestedStartEpochMs)
        assertEquals(epoch(2026, 3, 2, 0, 0, 0, 0), invalid.requestedEndEpochMs)
    }

    @Test
    fun duplicateIdSameWeekKeepsLargerDuration() {
        val first = record("dup", epoch(2026, 3, 2, 8, 0, 0, 0), 1_000L)
        val second = record("dup", epoch(2026, 3, 3, 20, 0, 0, 0), 3_000L)
        val result = asAccumulated(
            WeeklyReadingAccumulator.accumulate(
                listOf(first, second),
                epoch(2026, 3, 2, 0, 0, 0, 0),
                epoch(2026, 3, 9, 0, 0, 0, 0),
            ),
        )
        assertEquals(1, result.duplicates.size)
        assertEquals("dup", result.duplicates.first().recordId)
        assertEquals(3_000L, result.duplicates.first().keptDurationMs)
        assertEquals(1_000L, result.duplicates.first().droppedDurationMs)
        assertEquals(3_000L, result.weeks.first().totalDurationMs)
        assertEquals(listOf("dup"), result.weeks.first().sourceRecordIds)
    }

    @Test
    fun accumulationIsDeterministicAcrossRepeatedCalls() {
        val records = listOf(
            record("a", epoch(2026, 3, 2, 8, 0, 0, 0), 10_000L),
            record("b", epoch(2026, 3, 5, 12, 0, 0, 0), 20_000L),
            record("c", epoch(2026, 3, 9, 9, 0, 0, 0), 30_000L),
        )
        val rangeStart = epoch(2026, 3, 2, 0, 0, 0, 0)
        val rangeEnd = epoch(2026, 3, 16, 0, 0, 0, 0)
        val firstRun = WeeklyReadingAccumulator.accumulate(records, rangeStart, rangeEnd)
        val secondRun = WeeklyReadingAccumulator.accumulate(records, rangeStart, rangeEnd)
        assertEquals(firstRun, secondRun)
    }

    @Test
    fun recordOutsideRangeIsTracedNotDropped() {
        // 记录落在 W09（区间 W10—W11 之外），进区间外留痕，不进任何周汇总。
        val outside = record("x", epoch(2026, 2, 25, 10, 0, 0, 0), 5_000L)
        val result = asAccumulated(
            WeeklyReadingAccumulator.accumulate(
                listOf(outside),
                epoch(2026, 3, 2, 0, 0, 0, 0),
                epoch(2026, 3, 9, 0, 0, 0, 0),
            ),
        )
        assertEquals(1, result.outOfRangeRecords.size)
        assertEquals("x", result.outOfRangeRecords.first().recordId)
        assertEquals("2026-W09", result.outOfRangeRecords.first().weekKey)
        assertTrue(result.weeks.all { it.isBackfilled })
    }

    @Test
    fun backfilledWeekCarriesNoSourceIds() {
        // 唯一记录落在区间外，区间内那一周是补零行：源 id 必须为空，时长为 0。
        val outside = record("z", epoch(2026, 2, 25, 10, 0, 0, 0), 5_000L)
        val result = asAccumulated(
            WeeklyReadingAccumulator.accumulate(
                listOf(outside),
                epoch(2026, 3, 2, 0, 0, 0, 0),
                epoch(2026, 3, 2, 0, 0, 0, 0),
            ),
        )
        assertEquals(1, result.weeks.size)
        assertEquals(true, result.weeks.first().isBackfilled)
        assertEquals(0, result.weeks.first().sourceRecordIds.size)
        assertEquals(0L, result.weeks.first().totalDurationMs)
    }

    @Test
    fun abnormalRecordDoesNotReduceValidWeekTotal() {
        val valid = record("good", epoch(2026, 3, 2, 8, 0, 0, 0), 15_000L)
        val bad = record("bad", epoch(2026, 3, 3, 9, 0, 0, 0), -5L)
        val result = asAccumulated(
            WeeklyReadingAccumulator.accumulate(
                listOf(valid, bad),
                epoch(2026, 3, 2, 0, 0, 0, 0),
                epoch(2026, 3, 9, 0, 0, 0, 0),
            ),
        )
        assertEquals(1, result.abnormalRecords.size)
        assertEquals(15_000L, result.weeks.first().totalDurationMs)
        assertEquals(listOf("good"), result.weeks.first().sourceRecordIds)
    }
}
