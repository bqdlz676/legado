package io.legado.app.core.a2.duration2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * duration2 三件（IntervalCalc / Model / DurationStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：半开区间交并差；档位四舍五入半值向上；
 * 跨零点钟点差按 t2+1440-t1；越界钟点夹回一日内并标 CLAMPED；统计三态分桶对账。
 */
class Duration2Test {

    private fun span(start: Long, end: Long, mark: Mark2 = Mark2.PLAIN) =
        HalfOpenSpan(start, end, mark)

    /** 正例：重叠两段取交，落 [3,8)。 */
    @Test
    fun intersectOverlap() {
        val result = IntervalCalc.intersect(span(0, 10), span(3, 8))
        assertEquals(3L, result.start)
        assertEquals(8L, result.end)
        assertEquals(Mark2.PLAIN, result.mark)
    }

    /** 边界：端点相接无重叠，交集为零长并标 INVALID。 */
    @Test
    fun intersectTouchingIsEmpty() {
        val result = IntervalCalc.intersect(span(0, 5), span(5, 10))
        assertEquals(0L, result.length)
        assertEquals(Mark2.INVALID, result.mark)
    }

    /** 非法收口：完全相离两段交集为空。 */
    @Test
    fun intersectDisjointIsEmpty() {
        val result = IntervalCalc.intersect(span(0, 2), span(5, 7))
        assertEquals(Mark2.INVALID, result.mark)
    }

    /** 正例：重叠两段合并为 [0,10)。 */
    @Test
    fun unionOverlapMerges() {
        val result = IntervalCalc.union(span(0, 10), span(3, 8))
        requireNotNull(result)
        assertEquals(0L, result.start)
        assertEquals(10L, result.end)
    }

    /** 边界：端点相接允许合并为一段。 */
    @Test
    fun unionTouchingMerges() {
        val result = IntervalCalc.union(span(0, 5), span(5, 10))
        requireNotNull(result)
        assertEquals(0L, result.start)
        assertEquals(10L, result.end)
    }

    /** 非法收口：相离两段不强行并成一段，返 null。 */
    @Test
    fun unionDisjointReturnsNull() {
        assertNull(IntervalCalc.union(span(0, 2), span(5, 7)))
    }

    /** 正例：中段被抠去，剩左右两段。 */
    @Test
    fun differenceRemovesMiddle() {
        val result = IntervalCalc.difference(span(0, 10), span(3, 7))
        assertEquals(2, result.size)
        assertEquals(0L, result[0].start)
        assertEquals(3L, result[0].end)
        assertEquals(7L, result[1].start)
        assertEquals(10L, result[1].end)
    }

    /** 边界：无重叠时差集原样返回被减段。 */
    @Test
    fun differenceNoOverlapKeepsA() {
        val result = IntervalCalc.difference(span(0, 4), span(6, 9))
        assertEquals(1, result.size)
        assertEquals(0L, result[0].start)
        assertEquals(4L, result[0].end)
    }

    /** 正例：就近五档，7 归 5、8 归 10（半值向上）。 */
    @Test
    fun roundToFiveTierHalfUp() {
        assertEquals(5L, IntervalCalc.roundToTier(7, RoundTier.FIVE).rounded)
        assertEquals(10L, IntervalCalc.roundToTier(8, RoundTier.FIVE).rounded)
    }

    /** 边界：就近十五档，22 归 15、23 归 30。 */
    @Test
    fun roundToFifteenTierBoundary() {
        assertEquals(15L, IntervalCalc.roundToTier(22, RoundTier.FIFTEEN).rounded)
        assertEquals(30L, IntervalCalc.roundToTier(23, RoundTier.FIFTEEN).rounded)
    }

    /** 非法收口：负时长取整归零并标 INVALID。 */
    @Test
    fun roundNegativeIsInvalid() {
        val result = IntervalCalc.roundToTier(-4, RoundTier.FIVE)
        assertEquals(0L, result.rounded)
        assertEquals(Mark2.INVALID, result.mark)
    }

    /** 正例：同日两钟点差 60 分钟，不跨夜。 */
    @Test
    fun wallGapSameDay() {
        val gap = IntervalCalc.wallGap(60, 120)
        assertEquals(60L, gap.minutes)
        assertFalse(gap.crossesMidnight)
        assertEquals(Mark2.PLAIN, gap.mark)
    }

    /** 正例：23:00 到次日 01:00 跨零点，间隔 120 分钟。 */
    @Test
    fun wallGapCrossesMidnight() {
        val gap = IntervalCalc.wallGap(1380, 60)
        assertEquals(120L, gap.minutes)
        assertTrue(gap.crossesMidnight)
    }

    /** 边界：同一钟点间隔为 0，不记跨夜。 */
    @Test
    fun wallGapEqualIsZero() {
        val gap = IntervalCalc.wallGap(720, 720)
        assertEquals(0L, gap.minutes)
        assertFalse(gap.crossesMidnight)
    }

    /** 非法收口：钟点越界夹回 1439 并标 CLAMPED；统计快照三态对账。 */
    @Test
    fun wallGapOutOfRangeClamped() {
        val gap = IntervalCalc.wallGap(1500, 60)
        assertEquals(Mark2.CLAMPED, gap.mark)
        assertEquals(61L, gap.minutes)
        assertTrue(gap.crossesMidnight)

        val recorder = DurationStats2Recorder()
        recorder.recordGap(gap)
        recorder.recordRound(IntervalCalc.roundToTier(-1, RoundTier.ONE))
        val snap = recorder.snapshot()
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(DurationStats2.Empty.gapCount, 0)
    }
}
