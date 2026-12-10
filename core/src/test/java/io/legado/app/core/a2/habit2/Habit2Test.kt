package io.legado.app.core.a2.habit2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * habit2 三件（Streak / Trend / HabitStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：同日多次算一天；断档超阈值清零标 broken；
 * 近 N 日斜率判上升/平稳/下降；样本不足标 sparse 不判；N ≤0 标 invalid；
 * 画像收口连续天数、最长连续、三项边界计数与日均时长。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Habit2Test {

    /** 正常：相邻自然日串成连续段，当前与最长连续一致。 */
    @Test
    fun consecutiveDaysBuildStreak() {
        val result = Streak.compute(
            listOf(
                DayActivity(0, 20),
                DayActivity(1, 20),
                DayActivity(2, 20),
            )
        )
        assertEquals(3, result.currentStreak)
        assertEquals(3, result.longestStreak)
        assertEquals(0, result.brokenCount)
        assertEquals(3, result.activeDays)
    }

    /** 边界：同日多次上报只算一天，分钟数合并。 */
    @Test
    fun sameDayMultipleCountsOnce() {
        val result = Streak.compute(
            listOf(
                DayActivity(0, 20),
                DayActivity(0, 10),
            )
        )
        assertEquals(1, result.activeDays)
        assertEquals(1, result.currentStreak)
        assertEquals(30, result.totalMinutes)
    }

    /** 边界：连续缺席两天及以上，断档超阈值清零标 broken。 */
    @Test
    fun breakOverThresholdResetsStreak() {
        val result = Streak.compute(
            listOf(
                DayActivity(0, 20),
                DayActivity(3, 20),
            )
        )
        assertEquals(1, result.brokenCount)
        assertEquals(1, result.currentStreak)
    }

    /** 正常：只漏一天在容忍阈值内，不断档，连续段照常累加。 */
    @Test
    fun singleMissedDayIsTolerated() {
        val result = Streak.compute(
            listOf(
                DayActivity(0, 20),
                DayActivity(2, 20),
            )
        )
        assertEquals(0, result.brokenCount)
        assertEquals(2, result.currentStreak)
    }

    /** 正常：断档后新段再起，最长连续保留历史峰值。 */
    @Test
    fun longestStreakKeptAfterBreak() {
        val result = Streak.compute(
            listOf(
                DayActivity(0, 20),
                DayActivity(1, 20),
                DayActivity(4, 20),
                DayActivity(5, 20),
                DayActivity(6, 20),
            )
        )
        assertEquals(3, result.longestStreak)
        assertEquals(3, result.currentStreak)
        assertEquals(1, result.brokenCount)
    }

    /** 边界：空活动清单返回全零基线，不除零、不抛错。 */
    @Test
    fun emptyActivitiesReturnZeroBaseline() {
        val result = Streak.compute(emptyList())
        assertEquals(0, result.currentStreak)
        assertEquals(0, result.longestStreak)
        assertEquals(0, result.activeDays)
        assertEquals(0, result.totalMinutes)
    }

    /** 正常：分钟数逐日走高，斜率显著为正判 RISING。 */
    @Test
    fun trendRisingOnIncreasingMinutes() {
        val result = Trend.judge(
            listOf(
                TrendSample(0, 10),
                TrendSample(1, 20),
                TrendSample(2, 30),
            ),
            n = 3,
        )
        assertEquals(TrendVerdict.RISING, result.verdict)
        assertFalse(result.sparse)
        assertFalse(result.invalid)
    }

    /** 正常：分钟数逐日走低，斜率显著为负判 FALLING。 */
    @Test
    fun trendFallingOnDecreasingMinutes() {
        val result = Trend.judge(
            listOf(
                TrendSample(0, 30),
                TrendSample(1, 20),
                TrendSample(2, 10),
            ),
            n = 3,
        )
        assertEquals(TrendVerdict.FALLING, result.verdict)
    }

    /** 正常：分钟数在零附近抖动，斜率落在带宽内判 FLAT。 */
    @Test
    fun trendFlatWithinBand() {
        val result = Trend.judge(
            listOf(
                TrendSample(0, 10),
                TrendSample(1, 11),
                TrendSample(2, 10),
            ),
            n = 3,
        )
        assertEquals(TrendVerdict.FLAT, result.verdict)
    }

    /** 边界：样本数少于近 N 日要求，标 sparse，不下方向结论。 */
    @Test
    fun sparseWhenSamplesLessThanWindow() {
        val result = Trend.judge(
            listOf(TrendSample(0, 10), TrendSample(1, 20)),
            n = 3,
        )
        assertTrue(result.sparse)
        assertNull(result.verdict)
        assertEquals(2, result.sampleSize)
    }

    /** 非法输入：窗口长度 N ≤ 0 标 invalid，不判方向。 */
    @Test
    fun invalidWhenWindowNonPositive() {
        val zero = Trend.judge(emptyList(), n = 0)
        assertTrue(zero.invalid)
        assertNull(zero.verdict)
        val negative = Trend.judge(emptyList(), n = -1)
        assertTrue(negative.invalid)
    }

    /** 边界：同日重复样本合并分钟数，合并后不足窗口仍标 sparse。 */
    @Test
    fun trendDeduplicatesSameDay() {
        val result = Trend.judge(
            listOf(
                TrendSample(0, 10),
                TrendSample(0, 15),
            ),
            n = 2,
        )
        assertTrue(result.sparse)
        assertEquals(1, result.sampleSize)
    }

    /** 正常：画像归拢连续段计数与趋势边界计数，日均按活动日摊算。 */
    @Test
    fun habitStatsAggregatesStreakAndTrends() {
        val streak = Streak.compute(
            listOf(DayActivity(0, 30), DayActivity(1, 30))
        )
        val stats = HabitStatsBuilder.build(
            streak,
            listOf(
                Trend.judge(listOf(TrendSample(0, 10)), n = 3),
                Trend.judge(emptyList(), n = 0),
            ),
        )
        assertEquals(2, stats.currentStreak)
        assertEquals(2, stats.longestStreak)
        assertEquals(1, stats.sparseCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(30.0, stats.avgMinutesPerActiveDay, 1e-9)
    }
}
