package io.legado.app.core.a2.rescope2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rescope2 三件（RescopeKernel2 / Model / Rescope2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：[s,e) 左闭右开；相交合并；端点相接推定并入；零长钳制剔除；
 * 反向区间留存为非法；域内空洞逐段精确；单调性按给定起点 / 终点非递减校验。
 */
class Rescope2Test {

    /** 正例：两段互不相交，归并后仍为两段，中间留一条缝，PLAIN。 */
    @Test
    fun mergeDisjointKeepsTwoSegments() {
        val result = RescopeKernel2.merge(
            listOf(Rescope2Interval2(0, 2), Rescope2Interval2(3, 5)),
        )
        assertEquals(listOf(Rescope2Interval2(0, 2), Rescope2Interval2(3, 5)), result.merged)
        assertEquals(listOf(Rescope2Gap2(2, 3)), result.gaps)
        assertEquals(Rescope2Probe2.PLAIN, result.mark)
    }

    /** 正例：两段真相交，归并为一段 [0,5)。 */
    @Test
    fun mergeOverlapCombines() {
        val result = RescopeKernel2.merge(
            listOf(Rescope2Interval2(0, 3), Rescope2Interval2(2, 5)),
        )
        assertEquals(listOf(Rescope2Interval2(0, 5)), result.merged)
        assertEquals(0, result.assumedCount)
        assertEquals(Rescope2Probe2.PLAIN, result.mark)
    }

    /** 推定：端点相接 [0,2) 与 [2,4) 被推定并入同一段，assumedCount=1，标 ASSUMED。 */
    @Test
    fun mergeAdjacentTouchingAssumed() {
        val result = RescopeKernel2.merge(
            listOf(Rescope2Interval2(0, 2), Rescope2Interval2(2, 4)),
        )
        assertEquals(listOf(Rescope2Interval2(0, 4)), result.merged)
        assertEquals(1, result.assumedCount)
        assertEquals(Rescope2Probe2.ASSUMED, result.mark)
    }

    /** 正例：内层区间被外层包含，归并保留外层边界。 */
    @Test
    fun mergeNestedIntoOuter() {
        val result = RescopeKernel2.merge(
            listOf(Rescope2Interval2(0, 10), Rescope2Interval2(3, 5)),
        )
        assertEquals(listOf(Rescope2Interval2(0, 10)), result.merged)
        assertTrue(result.gaps.isEmpty())
    }

    /** 钳制：零长区间按空段剔除，计入 zeroCount，标 CLAMPED。 */
    @Test
    fun mergeZeroLengthClamped() {
        val result = RescopeKernel2.merge(
            listOf(Rescope2Interval2(1, 1), Rescope2Interval2(0, 2)),
        )
        assertEquals(listOf(Rescope2Interval2(0, 2)), result.merged)
        assertEquals(1, result.zeroCount)
        assertEquals(Rescope2Probe2.CLAMPED, result.mark)
    }

    /** 非法：end < start 原样留存为非法区间，不归并，标 INVALID。 */
    @Test
    fun mergeReversedInvalid() {
        val result = RescopeKernel2.merge(listOf(Rescope2Interval2(5, 2)))
        assertEquals(emptyList<Rescope2Interval2>(), result.merged)
        assertEquals(listOf(Rescope2Interval2(5, 2)), result.invalid)
        assertEquals(Rescope2Probe2.INVALID, result.mark)
    }

    /** 边界：空输入归 INVALID，三段回执全空、计数归零。 */
    @Test
    fun mergeEmptyInvalidBaseline() {
        val result = RescopeKernel2.merge(emptyList())
        assertTrue(result.merged.isEmpty())
        assertTrue(result.gaps.isEmpty())
        assertTrue(result.invalid.isEmpty())
        assertEquals(0, result.zeroCount)
        assertEquals(0, result.assumedCount)
        assertEquals(Rescope2Probe2.INVALID, result.mark)
    }

    /** 长度：左闭右开长度精确为 end - start。 */
    @Test
    fun lengthOfExact() {
        assertEquals(4, RescopeKernel2.lengthOf(Rescope2Interval2(0, 4)))
        assertEquals(0, RescopeKernel2.lengthOf(Rescope2Interval2(3, 3)))
    }

    /** 空洞：两条分离区间之间的缝精确为 [2,5)。 */
    @Test
    fun gapsBetweenSeparateIntervals() {
        val result = RescopeKernel2.merge(
            listOf(Rescope2Interval2(0, 2), Rescope2Interval2(5, 7)),
        )
        assertEquals(listOf(Rescope2Gap2(2, 5)), result.gaps)
        assertEquals(3, result.gaps.first().length)
    }

    /** 域内空洞：域 [0,10) 被 [2,4)、[6,8) 覆盖，三段未覆盖缝精确。 */
    @Test
    fun gapsWithinDomainExact() {
        val gaps = RescopeKernel2.findGaps(
            listOf(Rescope2Interval2(2, 4), Rescope2Interval2(6, 8)),
            domainStart = 0,
            domainEnd = 10,
        )
        assertEquals(
            listOf(Rescope2Gap2(0, 2), Rescope2Gap2(4, 6), Rescope2Gap2(8, 10)),
            gaps,
        )
    }

    /** 单调：起点、终点均非递减判为单调。 */
    @Test
    fun isMonotonicTrue() {
        assertTrue(
            RescopeKernel2.isMonotonic(
                listOf(Rescope2Interval2(0, 1), Rescope2Interval2(2, 3)),
            ),
        )
    }

    /** 非单调：起点回退判为不单调。 */
    @Test
    fun isMonotonicFalseOnBacktrack() {
        assertFalse(
            RescopeKernel2.isMonotonic(
                listOf(Rescope2Interval2(2, 3), Rescope2Interval2(0, 1)),
            ),
        )
    }

    /** 合法性：反向区间判为非法。 */
    @Test
    fun isValidFalseForReversed() {
        assertFalse(RescopeKernel2.isValid(Rescope2Interval2(5, 2)))
        assertTrue(RescopeKernel2.isValid(Rescope2Interval2(2, 5)))
    }

    /** 可复现：同一输入两次归并，分段与非法留存逐段一致。 */
    @Test
    fun mergeReproducibleTwoRuns() {
        val raw = listOf(
            Rescope2Interval2(0, 3),
            Rescope2Interval2(2, 5),
            Rescope2Interval2(5, 5),
            Rescope2Interval2(9, 4),
        )
        val first = RescopeKernel2.merge(raw)
        val second = RescopeKernel2.merge(raw)
        assertEquals(first.merged, second.merged)
        assertEquals(first.gaps, second.gaps)
        assertEquals(first.invalid, second.invalid)
    }

    /** 统计：四条回执分桶 PLAIN / ASSUMED / CLAMPED / INVALID，计数逐项对账；Empty 全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val recorder = Rescope2Stats2Recorder()
        val plain = RescopeKernel2.merge(listOf(Rescope2Interval2(0, 2), Rescope2Interval2(3, 5)))
        val assumed = RescopeKernel2.merge(listOf(Rescope2Interval2(0, 2), Rescope2Interval2(2, 4)))
        val clamped = RescopeKernel2.merge(listOf(Rescope2Interval2(1, 1), Rescope2Interval2(0, 2)))
        val invalid = RescopeKernel2.merge(listOf(Rescope2Interval2(5, 2)))
        recorder.recordResult(plain, 2)
        recorder.recordResult(assumed, 2)
        recorder.recordResult(clamped, 2)
        recorder.recordResult(invalid, 1)

        val snap = recorder.snapshot()
        assertEquals(4, snap.rounds)
        assertEquals(7, snap.intervalCount)
        assertEquals(4, snap.mergedCount)
        assertEquals(1, snap.gapCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.zeroCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.assumedBucket)
        assertEquals(1, snap.clampedBucket)
        assertEquals(1, snap.invalidBucket)
        assertEquals(0, Rescope2Stats2.Empty.mergedCount)
        assertEquals(0, Rescope2Stats2.Empty.invalidBucket)
    }
}
