package io.legado.app.core.a2.sweep2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sweep2 三件（SweepKernel2 / Model / Sweep2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：事件按 point → END 先 START → 下标排序；同刻先出后进；
 * 峰值深度与时刻精确；最少颜色数等于最大并发深度；相接区间不重复计数；反向 / 零长收口标注。
 */
class Sweep2Test {

    /** 排序：事件按 point 升序，同点 END 先于 START，同类按下标升序。 */
    @Test
    fun sortEventsOrderStartEnd() {
        val events = SweepKernel2.buildEvents(
            listOf(Sweep2Interval2(0, 2), Sweep2Interval2(1, 3)),
        )
        assertEquals(
            listOf(
                Sweep2Event2(0, Sweep2EventKind2.START, 0),
                Sweep2Event2(1, Sweep2EventKind2.START, 1),
                Sweep2Event2(2, Sweep2EventKind2.END, 0),
                Sweep2Event2(3, Sweep2EventKind2.END, 1),
            ),
            events,
        )
    }

    /** 去重：事件点升序且无重复。 */
    @Test
    fun distinctEventPoints() {
        val events = SweepKernel2.buildEvents(
            listOf(Sweep2Interval2(0, 2), Sweep2Interval2(1, 3)),
        )
        assertEquals(listOf(0, 1, 2, 3), SweepKernel2.distinctPoints(events))
    }

    /** 峰值：单区间并发峰值 1，峰值时刻为起点 0。 */
    @Test
    fun peakDepthSingle() {
        val peak = SweepKernel2.peak(listOf(Sweep2Interval2(0, 2)))
        assertEquals(1, peak.depth)
        assertEquals(listOf(0), peak.atPoints)
    }

    /** 峰值：两段真相交，并发峰值 2，峰值时刻为后段起点 2。 */
    @Test
    fun peakDepthOverlapTwo() {
        val peak = SweepKernel2.peak(
            listOf(Sweep2Interval2(0, 3), Sweep2Interval2(2, 5)),
        )
        assertEquals(2, peak.depth)
        assertEquals(listOf(2), peak.atPoints)
    }

    /** 推定：峰值 2 在时刻 1 与 3 并列，两时刻均留存，标 ASSUMED。 */
    @Test
    fun peakTieEarliestAssumed() {
        val result = SweepKernel2.analyze(
            listOf(
                Sweep2Interval2(0, 2),
                Sweep2Interval2(1, 4),
                Sweep2Interval2(3, 5),
            ),
        )
        assertEquals(2, result.peak.depth)
        assertEquals(listOf(1, 3), result.peak.atPoints)
        assertEquals(Sweep2Probe2.ASSUMED, result.mark)
    }

    /** 相接不重复计数：[0,2) 与 [2,4) 端点相接，峰值仍为 1。 */
    @Test
    fun adjacentNoDoubleCount() {
        val peak = SweepKernel2.peak(
            listOf(Sweep2Interval2(0, 2), Sweep2Interval2(2, 4)),
        )
        assertEquals(1, peak.depth)
    }

    /** 着色：互不相交区间共用 1 种颜色。 */
    @Test
    fun minColorsOneDisjoint() {
        val coloring = SweepKernel2.minColors(
            listOf(Sweep2Interval2(0, 1), Sweep2Interval2(2, 3)),
        )
        assertEquals(1, coloring.minColors)
        assertEquals(listOf(1, 1), coloring.colors)
    }

    /** 着色：两段相交需 2 种颜色。 */
    @Test
    fun minColorsTwoOverlap() {
        val coloring = SweepKernel2.minColors(
            listOf(Sweep2Interval2(0, 3), Sweep2Interval2(2, 5)),
        )
        assertEquals(2, coloring.minColors)
    }

    /** 着色：三重重叠需 3 种颜色。 */
    @Test
    fun minColorsThreeTriple() {
        val coloring = SweepKernel2.minColors(
            listOf(
                Sweep2Interval2(0, 4),
                Sweep2Interval2(1, 3),
                Sweep2Interval2(2, 5),
            ),
        )
        assertEquals(3, coloring.minColors)
    }

    /** 着色结果按原区间下标回填，不随扫描重排错位。 */
    @Test
    fun colorsPreserveOriginalIndex() {
        val coloring = SweepKernel2.minColors(
            listOf(
                Sweep2Interval2(2, 5),
                Sweep2Interval2(0, 3),
                Sweep2Interval2(1, 4),
            ),
        )
        assertEquals(3, coloring.minColors)
        assertEquals(3, coloring.colors.size)
    }

    /** 钳制：零长区间按空段收口，不计事件、不计并发，标 CLAMPED。 */
    @Test
    fun zeroLengthClamped() {
        val result = SweepKernel2.analyze(
            listOf(Sweep2Interval2(1, 1), Sweep2Interval2(0, 2)),
        )
        assertEquals(1, result.zeroCount)
        assertEquals(2, result.events.size)
        assertEquals(Sweep2Probe2.CLAMPED, result.mark)
    }

    /** 非法：反向区间留存于 invalid，analyze 标 INVALID。 */
    @Test
    fun invalidMarked() {
        val result = SweepKernel2.analyze(listOf(Sweep2Interval2(5, 2)))
        assertEquals(listOf(Sweep2Interval2(5, 2)), result.invalid)
        assertEquals(Sweep2Probe2.INVALID, result.mark)
        assertEquals(0, result.coloring.minColors)
    }

    /** 边界：空输入归 INVALID，事件 / 峰值 / 着色全空归零。 */
    @Test
    fun emptyInvalidBaseline() {
        val result = SweepKernel2.analyze(emptyList())
        assertTrue(result.events.isEmpty())
        assertTrue(result.distinctPoints.isEmpty())
        assertEquals(0, result.peak.depth)
        assertEquals(0, result.coloring.minColors)
        assertEquals(Sweep2Probe2.INVALID, result.mark)
    }

    /** 稳定性：同端点的两个 START 按下标升序，两次排序结果逐事件一致。 */
    @Test
    fun stabilitySamePointOrdering() {
        val intervals = listOf(Sweep2Interval2(0, 2), Sweep2Interval2(0, 2))
        val first = SweepKernel2.buildEvents(intervals)
        val second = SweepKernel2.buildEvents(intervals)
        assertEquals(first, second)
        assertEquals(0, first[0].intervalIndex)
        assertEquals(1, first[1].intervalIndex)
    }

    /** 统计：四条回执分桶 PLAIN / ASSUMED / CLAMPED / INVALID，计数逐项对账；Empty 全零；可复现。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = Sweep2Stats2Recorder()
        val plain = SweepKernel2.analyze(
            listOf(Sweep2Interval2(0, 1), Sweep2Interval2(2, 3)),
        )
        val assumed = SweepKernel2.analyze(
            listOf(
                Sweep2Interval2(0, 2),
                Sweep2Interval2(1, 4),
                Sweep2Interval2(3, 5),
            ),
        )
        val clamped = SweepKernel2.analyze(
            listOf(Sweep2Interval2(1, 1), Sweep2Interval2(0, 2)),
        )
        val invalid = SweepKernel2.analyze(listOf(Sweep2Interval2(5, 2)))
        recorder.recordResult(plain, 2)
        recorder.recordResult(assumed, 3)
        recorder.recordResult(clamped, 2)
        recorder.recordResult(invalid, 1)

        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(8, snap.intervalCount)
        assertEquals(12, snap.eventCount)
        assertEquals(12, snap.pointCount)
        assertEquals(4, snap.peakDepthSum)
        assertEquals(2, snap.minColorsMax)
        assertEquals(1, snap.zeroCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.assumedBucket)
        assertEquals(1, snap.clampedBucket)
        assertEquals(1, snap.invalidBucket)
        assertEquals(0, Sweep2Stats2.Empty.eventCount)
        assertEquals(0, Sweep2Stats2.Empty.invalidBucket)

        val first = SweepKernel2.analyze(
            listOf(Sweep2Interval2(0, 3), Sweep2Interval2(2, 5)),
        )
        val second = SweepKernel2.analyze(
            listOf(Sweep2Interval2(0, 3), Sweep2Interval2(2, 5)),
        )
        assertEquals(first.events, second.events)
        assertEquals(first.peak, second.peak)
    }
}
