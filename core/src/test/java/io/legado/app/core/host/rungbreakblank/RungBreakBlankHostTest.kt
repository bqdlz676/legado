package io.legado.app.core.host.rungbreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * rungbreakblank 宿主测试。
 * 覆盖：六种兜底类别、正常件、非空确定对象、错误码、回填值在区间内、
 * 幂等、部分 NaN 路由、统计累计。
 */
class RungBreakBlankHostTest {

    private val host = RungBreakBlankHost()

    private fun specOf(rise: Double, diam: Double, spacing: Double) =
        (host.guard(rise, diam, spacing, 1L) as BlankState.Guarded).spec

    @Test
    fun emptyShape_allZero() {
        val spec = specOf(0.0, 0.0, 0.0)
        assertEquals(FallbackKind.EmptyShape, spec.kind)
        assertEquals(1, spec.errorCode)
    }

    @Test
    fun zeroStile_diamZero() {
        val spec = specOf(3000.0, 0.0, 250.0)
        assertEquals(FallbackKind.ZeroStile, spec.kind)
        assertEquals(2, spec.errorCode)
    }

    @Test
    fun negativeSpacing_stepNegative() {
        val spec = specOf(3000.0, 30.0, -50.0)
        assertEquals(FallbackKind.NegativeSpacing, spec.kind)
        assertEquals(3, spec.errorCode)
    }

    @Test
    fun allNan_fullNaN() {
        val spec = specOf(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(FallbackKind.AllNan, spec.kind)
        assertEquals(4, spec.errorCode)
    }

    @Test
    fun oversize_riseHuge() {
        val spec = specOf(9000.0, 30.0, 250.0)
        assertEquals(FallbackKind.Oversize, spec.kind)
        assertEquals(5, spec.errorCode)
    }

    @Test
    fun undersize_riseTiny() {
        val spec = specOf(100.0, 30.0, 250.0)
        assertEquals(FallbackKind.Undersize, spec.kind)
        assertEquals(6, spec.errorCode)
    }

    @Test
    fun normal_inRange() {
        val spec = specOf(3000.0, 30.0, 250.0)
        assertEquals(FallbackKind.Normal, spec.kind)
        assertEquals(0, spec.errorCode)
    }

    @Test
    fun guardedSpec_neverNull() {
        val state = host.guard(Double.NaN, -1.0, 99999.0, 1L)
        assertNotNull(state)
        assertTrue(state is BlankState.Guarded)
        assertNotNull((state as BlankState.Guarded).spec)
    }

    @Test
    fun fallbackErrorCodeNonZero() {
        val cases = listOf(
            specOf(0.0, 0.0, 0.0),
            specOf(3000.0, 0.0, 250.0),
            specOf(3000.0, 30.0, -50.0),
            specOf(Double.NaN, Double.NaN, Double.NaN),
            specOf(9000.0, 30.0, 250.0),
            specOf(100.0, 30.0, 250.0),
        )
        for (spec in cases) {
            assertTrue(spec.errorCode != 0)
        }
    }

    @Test
    fun fallbackValuesFilledInRange() {
        val spec = specOf(9000.0, 0.0, -50.0)
        assertEquals(BlankCraft.DEFAULT_RISE_MM, spec.riseMm, 1e-9)
        assertEquals(BlankCraft.DEFAULT_DIAM_MM, spec.stileDiameterMm, 1e-9)
        assertEquals(BlankCraft.DEFAULT_SPACING_MM, spec.stepSpacingMm, 1e-9)
        assertTrue(spec.rungCount > 0)
    }

    @Test
    fun idempotent_sameInputEqualSpec() {
        val first = host.guard(100.0, 5.0, 90.0, 1700000000000L)
        val second = host.guard(100.0, 5.0, 90.0, 1700000000000L)
        assertEquals(first, second)
    }

    @Test
    fun oversizeDiam_routedOversize() {
        val spec = specOf(3000.0, 90.0, 250.0)
        assertEquals(FallbackKind.Oversize, spec.kind)
    }

    @Test
    fun undersizeSpacing_routedUndersize() {
        val spec = specOf(3000.0, 30.0, 100.0)
        assertEquals(FallbackKind.Undersize, spec.kind)
    }

    @Test
    fun partialNan_routedAllNan() {
        val spec = specOf(Double.NaN, 30.0, 250.0)
        assertEquals(FallbackKind.AllNan, spec.kind)
    }

    @Test
    fun negativeRise_routedNegativeSpacing() {
        val spec = specOf(-300.0, 30.0, 250.0)
        assertEquals(FallbackKind.NegativeSpacing, spec.kind)
    }

    @Test
    fun statsAccumulate_normalAndFallbackSeparated() {
        val normal = host.guard(3000.0, 30.0, 250.0, 1L)
        val big = host.guard(9000.0, 30.0, 250.0, 1L)
        val nan = host.guard(Double.NaN, 30.0, 250.0, 1L)
        var stats = BlankStats.Empty
        stats = BlankStats.accumulate(stats, normal)
        stats = BlankStats.accumulate(stats, big)
        stats = BlankStats.accumulate(stats, nan)
        assertEquals(3L, stats.inspections)
        assertEquals(1L, stats.normalCount)
        assertEquals(2L, stats.fallbackCount)
        assertEquals(1L, stats.oversizeCount)
        assertEquals(1L, stats.allNanCount)
    }

    @Test
    fun lowerBoundEndpointsResolveAsNormal() {
        val spec = specOf(BlankCraft.RISE_MIN_MM, BlankCraft.DIAM_MIN_MM, BlankCraft.SPACING_MIN_MM)
        assertEquals(FallbackKind.Normal, spec.kind)
        assertEquals(0, spec.errorCode)
        assertEquals(0, spec.issueCount)
        assertEquals(false, spec.filledDefault)
    }

    @Test
    fun upperBoundEndpointsResolveAsNormal() {
        val spec = specOf(BlankCraft.RISE_MAX_MM, BlankCraft.DIAM_MAX_MM, BlankCraft.SPACING_MAX_MM)
        assertEquals(FallbackKind.Normal, spec.kind)
        assertEquals(0, spec.errorCode)
    }
}
