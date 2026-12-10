package io.legado.app.core.a2.stat2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * stat2 三件（Session / Aggregate / StatStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：起止时刻派生净时长；时长为负判 invalid；
 * 跨零点按日切分标 split；按日/周/月归桶；空区间返空标 emptyRange；
 * 超长区间按最大跨度钳制标 clamped；统计会话数、三项边界计数、总时长与日均对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Stat2Test {

    private val day = Session.DAY_MILLIS
    private val hour = 3600_000L

    /** 正常：正常会话净时长 = 结束 - 开始，无 invalid/split 标记。 */
    @Test
    fun normalSessionDuration() {
        val session = Session(8 * hour, 8 * hour + 30 * 60_000L)
        assertFalse(session.invalid)
        assertEquals(30 * 60_000L, session.durationMillis)
        assertFalse(session.split)
    }

    /** 非法输入：结束早于开始判 invalid，净时长记 0，不返负数。 */
    @Test
    fun negativeDurationIsInvalid() {
        val session = Session(10 * hour, 8 * hour)
        assertTrue(session.invalid)
        assertEquals(0L, session.durationMillis)
        assertFalse(session.split)
    }

    /** 边界：起止落在不同自然日标 split。 */
    @Test
    fun crossMidnightMarksSplit() {
        val session = Session(23 * hour, day + 1 * hour)
        assertTrue(session.split)
        assertEquals(2 * hour, session.durationMillis)
    }

    /** 正常：同一天内起止不标 split。 */
    @Test
    fun sameDayNotSplit() {
        val session = Session(8 * hour, 12 * hour)
        assertFalse(session.split)
    }

    /** 正常：按日聚合，同日会话并入同一桶，时长与条数累加。 */
    @Test
    fun aggregateByDayMergesSameDay() {
        val sessions = listOf(
            Session(8 * hour, 9 * hour),
            Session(10 * hour, 11 * hour),
        )
        val result = SessionAggregate.aggregate(
            sessions, fromMillis = 0L, toMillis = day * 2,
            granularity = Granularity.DAY, maxSpanMillis = day * 30,
        )
        assertFalse(result.emptyRange)
        assertFalse(result.clamped)
        assertEquals(1, result.buckets.size)
        assertEquals(2L, result.buckets[0].sessionCount)
        assertEquals(2 * hour, result.buckets[0].durationMillis)
    }

    /** 正常：按周聚合，7 日内同桶，下一周另起一桶。 */
    @Test
    fun aggregateByWeekSplitsAcrossWeeks() {
        val sessions = listOf(
            Session(8 * hour, 9 * hour),
            Session(day * 6 + 8 * hour, day * 6 + 9 * hour),
            Session(day * 8 + 8 * hour, day * 8 + 9 * hour),
        )
        val result = SessionAggregate.aggregate(
            sessions, fromMillis = 0L, toMillis = day * 20,
            granularity = Granularity.WEEK, maxSpanMillis = day * 60,
        )
        assertEquals(2, result.buckets.size)
        assertEquals(2L, result.buckets[0].sessionCount)
        assertEquals(1L, result.buckets[1].sessionCount)
    }

    /** 正常：按月聚合，同月两日并入一桶，标签为 yyyy-MM。 */
    @Test
    fun aggregateByMonthMergesSameMonth() {
        val sessions = listOf(
            Session(8 * hour, 9 * hour),
            Session(day * 10 + 8 * hour, day * 10 + 9 * hour),
        )
        val result = SessionAggregate.aggregate(
            sessions, fromMillis = 0L, toMillis = day * 40,
            granularity = Granularity.MONTH, maxSpanMillis = day * 400,
        )
        assertEquals(1, result.buckets.size)
        assertEquals("1970-01", result.buckets[0].label)
    }

    /** 边界：起点晚于终点判 emptyRange，返空表。 */
    @Test
    fun reversedRangeIsEmptyRange() {
        val result = SessionAggregate.aggregate(
            listOf(Session(8 * hour, 9 * hour)),
            fromMillis = day, toMillis = 0L,
            granularity = Granularity.DAY, maxSpanMillis = day * 30,
        )
        assertTrue(result.emptyRange)
        assertTrue(result.buckets.isEmpty())
    }

    /** 边界：会话清单为空判 emptyRange。 */
    @Test
    fun emptySessionListIsEmptyRange() {
        val result = SessionAggregate.aggregate(
            emptyList(), fromMillis = 0L, toMillis = day,
            granularity = Granularity.DAY, maxSpanMillis = day * 30,
        )
        assertTrue(result.emptyRange)
        assertTrue(result.buckets.isEmpty())
    }

    /** 边界：跨度超出最大跨度被钳制，标 clamped；区间外会话不入桶。 */
    @Test
    fun overlongRangeClampsToMaxSpan() {
        val sessions = listOf(
            Session(8 * hour, 9 * hour),
            Session(day * 20 + 8 * hour, day * 20 + 9 * hour),
        )
        val result = SessionAggregate.aggregate(
            sessions, fromMillis = 0L, toMillis = day * 30,
            granularity = Granularity.DAY, maxSpanMillis = day * 10,
        )
        assertTrue(result.clamped)
        assertFalse(result.emptyRange)
        assertEquals(1, result.buckets.size)
        assertEquals(1L, result.buckets[0].sessionCount)
    }

    /** 对账：统计器累计会话数与总时长；invalid 会话不计入。 */
    @Test
    fun statsCountSessionsAndTotalDuration() {
        val recorder = StatStatsRecorder()
        recorder.record(Session(8 * hour, 9 * hour))
        recorder.record(Session(10 * hour, 8 * hour))
        val s = recorder.snapshot()
        assertEquals(1L, s.sessionCount)
        assertEquals(hour, s.totalDurationMillis)
        assertEquals(0L, s.emptyRangeCount)
        assertEquals(0L, s.clampedCount)
    }

    /** 对账：跨天会话计入 splitCount；日均按有阅读的不同天数摊。 */
    @Test
    fun splitCountedAndDailyAverage() {
        val recorder = StatStatsRecorder()
        recorder.record(Session(23 * hour, day + 1 * hour))
        recorder.record(Session(day + 8 * hour, day + 9 * hour))
        val s = recorder.snapshot()
        assertEquals(2L, s.sessionCount)
        assertEquals(1L, s.splitCount)
        assertEquals(3 * hour, s.totalDurationMillis)
        assertEquals(1.5 * hour, s.avgDurationPerDay, 1e-9)
    }

    /** 对账：空区间与钳制事件由统计器单独累计；空基线归零不除零。 */
    @Test
    fun boundaryEventsRecordedSeparately() {
        val recorder = StatStatsRecorder()
        recorder.recordEmptyRange()
        recorder.recordEmptyRange()
        recorder.recordClamped()
        val s = recorder.snapshot()
        assertEquals(2L, s.emptyRangeCount)
        assertEquals(1L, s.clampedCount)
        assertEquals(0.0, s.avgDurationPerDay, 1e-9)
        assertEquals(0L, StatStats.Empty.sessionCount)
    }
}
