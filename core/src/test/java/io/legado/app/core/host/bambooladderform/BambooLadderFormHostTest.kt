package io.legado.app.core.host.bambooladderform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bambooladderform 宿主测试。
 * 覆盖：正常成形、边界值（下界/上界/零/NaN/极大/极小）、非法入参、幂等、空态统计。
 */
class BambooLadderFormHostTest {

    private val host = BambooLadderFormHost()

    @Test
    fun standardForm_computedWithZeroErrorCode() {
        val state = host.evaluate(3000.0, 30.0, 250.0, 1700000000000L)
        assertTrue(state is FormState.Computed)
        val spec = (state as FormState.Computed).spec
        assertEquals(FormErrorCode.OK, spec.errorCode)
    }

    @Test
    fun rungCount_floorSegmentsPlusOne() {
        // 2500 / 250 = 10 段，踏棍 11 根：首踏贴地、末踏登顶。
        val state = host.evaluate(2500.0, 30.0, 250.0, 1700000000000L)
        val spec = (state as FormState.Computed).spec
        assertEquals(11, spec.rungCount)
    }

    @Test
    fun crossbarCount_rungsPlusTwoEndBars() {
        val state = host.evaluate(2500.0, 30.0, 250.0, 1700000000000L)
        val spec = (state as FormState.Computed).spec
        assertEquals(13, spec.crossbarCount)
    }

    @Test
    fun faceSlope_centerSpanPlusTwoDiamAllowance() {
        // 11 根踏棍：中心距 10·250=2500，出头 2·30=60，斜长 2560。
        val state = host.evaluate(2500.0, 30.0, 250.0, 1700000000000L)
        val spec = (state as FormState.Computed).spec
        assertEquals(2560.0, spec.faceSlopeMm, 0.001)
    }

    @Test
    fun riseNotPositive_failedCode1() {
        val state = host.evaluate(0.0, 30.0, 250.0, 1700000000000L)
        assertTrue(state is FormState.Failed)
        assertEquals(FormErrorCode.RISE_NOT_POSITIVE, (state as FormState.Failed).code)
    }

    @Test
    fun riseNegative_failedCode1() {
        val state = host.evaluate(-120.0, 30.0, 250.0, 1700000000000L)
        assertEquals(FormErrorCode.RISE_NOT_POSITIVE, (state as FormState.Failed).code)
    }

    @Test
    fun diamNotPositive_failedCode2() {
        val state = host.evaluate(3000.0, 0.0, 250.0, 1700000000000L)
        assertEquals(FormErrorCode.DIAM_NOT_POSITIVE, (state as FormState.Failed).code)
    }

    @Test
    fun spacingNotPositive_failedCode3_noDivideByZero() {
        // 步距为零是除零根源，宿主必须返回错误码而不是抛异常。
        val state = host.evaluate(3000.0, 30.0, 0.0, 1700000000000L)
        assertEquals(FormErrorCode.SPACING_NOT_POSITIVE, (state as FormState.Failed).code)
    }

    @Test
    fun nanParameter_failedCode7() {
        val state = host.evaluate(Double.NaN, 30.0, 250.0, 1700000000000L)
        assertEquals(FormErrorCode.HAS_NAN, (state as FormState.Failed).code)
    }

    @Test
    fun riseAboveMax_failedCode4() {
        val state = host.evaluate(7000.0, 30.0, 250.0, 1700000000000L)
        assertEquals(FormErrorCode.RISE_OUT_OF_RANGE, (state as FormState.Failed).code)
    }

    @Test
    fun riseBelowMin_failedCode4() {
        val state = host.evaluate(100.0, 30.0, 250.0, 1700000000000L)
        assertEquals(FormErrorCode.RISE_OUT_OF_RANGE, (state as FormState.Failed).code)
    }

    @Test
    fun diamAboveMax_failedCode5() {
        val state = host.evaluate(3000.0, 90.0, 250.0, 1700000000000L)
        assertEquals(FormErrorCode.DIAM_OUT_OF_RANGE, (state as FormState.Failed).code)
    }

    @Test
    fun diamBelowMin_failedCode5() {
        val state = host.evaluate(3000.0, 5.0, 250.0, 1700000000000L)
        assertEquals(FormErrorCode.DIAM_OUT_OF_RANGE, (state as FormState.Failed).code)
    }

    @Test
    fun spacingAboveMax_failedCode6() {
        val state = host.evaluate(3000.0, 30.0, 500.0, 1700000000000L)
        assertEquals(FormErrorCode.SPACING_OUT_OF_RANGE, (state as FormState.Failed).code)
    }

    @Test
    fun spacingBelowMin_failedCode6() {
        val state = host.evaluate(3000.0, 30.0, 100.0, 1700000000000L)
        assertEquals(FormErrorCode.SPACING_OUT_OF_RANGE, (state as FormState.Failed).code)
    }

    @Test
    fun boundaryValues_acceptedAtBothEnds() {
        val low = host.evaluate(FormCraft.RISE_MIN_MM, FormCraft.DIAM_MIN_MM, FormCraft.SPACING_MIN_MM, 1L)
        val high = host.evaluate(FormCraft.RISE_MAX_MM, FormCraft.DIAM_MAX_MM, FormCraft.SPACING_MAX_MM, 1L)
        assertTrue(low is FormState.Computed)
        assertTrue(high is FormState.Computed)
    }

    @Test
    fun idempotent_sameInputProducesEqualState() {
        val first = host.evaluate(3000.0, 30.0, 250.0, 1700000000000L)
        val second = host.evaluate(3000.0, 30.0, 250.0, 1700000000000L)
        assertEquals(first, second)
    }

    @Test
    fun statsAccumulate_okAndFailCountSeparated() {
        val ok = host.evaluate(3000.0, 30.0, 250.0, 1L)
        val bad = host.evaluate(0.0, 30.0, 250.0, 1L)
        var stats = FormStats.Empty
        stats = FormStats.accumulate(stats, ok)
        stats = FormStats.accumulate(stats, bad)
        assertEquals(2L, stats.evaluations)
        assertEquals(1L, stats.okCount)
        assertEquals(1L, stats.failCount)
        assertTrue(stats.totalCrossbars > 0L)
    }

    @Test
    fun successRate_okOverEvaluationsEmptyZero() {
        var stats = FormStats.Empty
        assertEquals(0.0, FormStats.successRate(stats), 1e-12)
        val ok = host.evaluate(2500.0, 30.0, 250.0, 1L)
        val bad = host.evaluate(0.0, 30.0, 250.0, 1L)
        stats = FormStats.accumulate(stats, ok)
        stats = FormStats.accumulate(stats, bad)
        assertEquals(0.5, FormStats.successRate(stats), 1e-12)
    }

    @Test
    fun averageLashingPerLadder_oneLadderTwentyTwoPointsEmptyZero() {
        var stats = FormStats.Empty
        assertEquals(0.0, FormStats.averageLashingPerLadder(stats), 1e-12)
        val ok = host.evaluate(2500.0, 30.0, 250.0, 1L)
        stats = FormStats.accumulate(stats, ok)
        assertEquals(22.0, FormStats.averageLashingPerLadder(stats), 1e-12)
        assertEquals(22L, stats.totalLashingPoints)
    }

    @Test
    fun idleStateDoesNotAccumulateSnapshotIsSelfView() {
        var stats = FormStats.Empty
        stats = FormStats.accumulate(stats, FormState.Idle)
        assertEquals(0L, stats.evaluations)
        assertEquals(stats, stats.snapshot())
    }
}
