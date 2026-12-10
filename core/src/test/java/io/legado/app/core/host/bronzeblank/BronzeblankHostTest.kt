package io.legado.app.core.host.bronzeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * bronzeblank 空态测试：覆盖空采样、单值、零腹深、全 NaN、极大、极小六种形态，
 * 外加幂等、路由分流与字段确定性断言。
 */
class BronzeblankHostTest {

    private val host = BronzeblankHost()

    @Test
    fun emptySampleReturnsDeterministicObject() {
        val sample = host.emptySample()
        assertTrue(sample.rimDiameter > 0.0)
        assertTrue(sample.bellyDepth > 0.0)
        assertTrue(sample.legHeight > 0.0)
        assertEquals(BlankKind.EMPTY_SAMPLE, sample.kind)
    }

    @Test
    fun singleValueRepeatedDimensionsEqual() {
        val sample = host.singleValue(80.0)
        assertEquals(80.0, sample.rimDiameter, 1e-9)
        assertEquals(80.0, sample.bellyDepth, 1e-9)
        assertEquals(80.0, sample.legHeight, 1e-9)
        assertEquals(BlankKind.SINGLE_VALUE, sample.kind)
    }

    @Test
    fun zeroBellyDepthRecordedZero() {
        val sample = host.zeroBelly(60.0, 20.0)
        assertEquals(0.0, sample.bellyDepth, 1e-9)
        assertEquals(BlankKind.ZERO_BELLY, sample.kind)
    }

    @Test
    fun allNaNNormalizedToDefaults() {
        val sample = host.allNaN()
        assertEquals(BLANK_DEFAULT_RIM, sample.rimDiameter, 1e-9)
        assertEquals(BLANK_DEFAULT_BELLY, sample.bellyDepth, 1e-9)
        assertEquals(BLANK_DEFAULT_LEG, sample.legHeight, 1e-9)
        assertEquals(BlankKind.ALL_NAN, sample.kind)
    }

    @Test
    fun hugeInputClampedBelowMax() {
        val sample = host.hugeClamped(9000.0, 8000.0, 7000.0)
        assertTrue(sample.rimDiameter <= BLANK_MAX_MM)
        assertTrue(sample.bellyDepth <= BLANK_MAX_MM)
        assertTrue(sample.legHeight <= BLANK_MAX_MM)
        assertEquals(BlankKind.HUGE_CLAMPED, sample.kind)
    }

    @Test
    fun tinyInputClampedAboveMin() {
        val sample = host.tinyClamped(0.2, 0.3, 0.1)
        assertTrue(sample.rimDiameter >= BLANK_MIN_MM)
        assertTrue(sample.bellyDepth >= BLANK_MIN_MM)
        assertTrue(sample.legHeight >= BLANK_MIN_MM)
        assertEquals(BlankKind.TINY_CLAMPED, sample.kind)
    }

    @Test
    fun emptySampleIdempotent() {
        val first = host.emptySample()
        val second = host.emptySample()
        assertEquals(first.rimDiameter, second.rimDiameter, 1e-9)
        assertEquals(first.kind, second.kind)
    }

    @Test
    fun singleValueNaNReturnsDefaults() {
        val sample = host.singleValue(Double.NaN)
        assertEquals(BLANK_DEFAULT_RIM, sample.rimDiameter, 1e-9)
        assertTrue(sample.normalized)
    }

    @Test
    fun singleValueInfiniteReturnsDefaults() {
        val sample = host.singleValue(Double.POSITIVE_INFINITY)
        assertEquals(BLANK_DEFAULT_RIM, sample.rimDiameter, 1e-9)
        assertEquals(BLANK_DEFAULT_RIM, sample.bellyDepth, 1e-9)
        assertEquals(BLANK_DEFAULT_RIM, sample.legHeight, 1e-9)
        assertTrue(sample.normalized)
        assertFalse(sample.rimDiameter.isInfinite())
    }

    @Test
    fun hugeClampedInfiniteClampedToBound() {
        val sample = host.hugeClamped(Double.POSITIVE_INFINITY, 100.0, 50.0)
        assertTrue(sample.rimDiameter <= BLANK_MAX_MM)
        assertFalse(sample.rimDiameter.isInfinite())
        assertEquals(BlankKind.HUGE_CLAMPED, sample.kind)
    }

    @Test
    fun hugeClampedRepeatable() {
        val first = host.hugeClamped(9000.0, 100.0, 50.0)
        val second = host.hugeClamped(9000.0, 100.0, 50.0)
        assertEquals(first.rimDiameter, second.rimDiameter, 1e-9)
    }

    @Test
    fun tinyClampedRepeatable() {
        val first = host.tinyClamped(0.2, 10.0, 5.0)
        val second = host.tinyClamped(0.2, 10.0, 5.0)
        assertEquals(first.legHeight, second.legHeight, 1e-9)
    }

    @Test
    fun zeroBellyNegativeLegNoCrash() {
        val sample = host.zeroBelly(60.0, -4.0)
        assertTrue(sample.legHeight > 0.0)
        assertTrue(sample.normalized)
    }

    @Test
    fun fullSampleRoutesNormal() {
        val sample = host.resolve(60.0, 40.0, 20.0)
        assertEquals(BlankKind.NORMAL, sample.kind)
        assertFalse(sample.normalized)
    }

    @Test
    fun allZeroRoutesEmptySample() {
        val sample = host.resolve(0.0, 0.0, 0.0)
        assertEquals(BlankKind.EMPTY_SAMPLE, sample.kind)
    }

    @Test
    fun allNaNRoutesMissingBranch() {
        val sample = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, sample.kind)
    }

    @Test
    fun allKindLabelsNonEmpty() {
        val samples = listOf(
            host.emptySample(),
            host.singleValue(70.0),
            host.zeroBelly(60.0, 20.0),
            host.allNaN(),
            host.hugeClamped(9000.0, 100.0, 50.0),
            host.tinyClamped(0.2, 10.0, 5.0)
        )
        assertTrue(samples.all { it.kind.label.isNotEmpty() })
    }

    @Test
    fun fallbackFieldsNoNaN() {
        val samples = listOf(
            host.resolve(Double.NaN, 0.0, -3.0),
            host.resolve(9000.0, 0.2, 10.0),
            host.singleValue(Double.NaN)
        )
        assertTrue(samples.all { !it.rimDiameter.isNaN() })
        assertTrue(samples.all { !it.bellyDepth.isNaN() })
        assertTrue(samples.all { !it.legHeight.isNaN() })
    }

    @Test
    fun tallyIdempotent() {
        val samples = listOf(
            host.resolve(60.0, 40.0, 20.0),
            host.resolve(0.0, 0.0, 0.0),
            host.hugeClamped(9000.0, 100.0, 50.0)
        )
        val first = BronzeblankStats().tally(samples)
        val second = BronzeblankStats().tally(samples)
        assertEquals(first.total, second.total)
        assertEquals(first.fallbackCount, second.fallbackCount)
        assertEquals(first.byKind, second.byKind)
    }

    @Test
    fun tallySeparatesFallbackFromNormal() {
        val samples = listOf(
            host.resolve(60.0, 40.0, 20.0),
            host.emptySample()
        )
        val stats = BronzeblankStats().tally(samples)
        assertEquals(1, stats.normalCount)
        assertEquals(1, stats.fallbackCount)
        assertTrue(stats.deterministic)
    }

    @Test
    fun resolveZeroBellyRoutesZeroBellyBranch() {
        val sample = host.resolve(60.0, 0.0, 20.0)
        assertEquals(BlankKind.ZERO_BELLY, sample.kind)
    }

    @Test
    fun resolveHugeAndTinyRouteClampBranches() {
        assertEquals(BlankKind.HUGE_CLAMPED, host.resolve(9000.0, 40.0, 20.0).kind)
        assertEquals(BlankKind.TINY_CLAMPED, host.resolve(0.2, 40.0, 20.0).kind)
    }

    @Test
    fun resolveEqualTripleRoutesSingleValue() {
        assertEquals(BlankKind.SINGLE_VALUE, host.resolve(70.0, 70.0, 70.0).kind)
    }

    @Test
    fun clampBoundariesEqualStayNormal() {
        assertEquals(BlankKind.NORMAL, host.resolve(BLANK_MAX_MM, 40.0, 20.0).kind)
        assertEquals(BlankKind.NORMAL, host.resolve(BLANK_MIN_MM, 40.0, 20.0).kind)
    }

    @Test
    fun normalPredicateAndRouteKindAndDefaultSample() {
        val normal = host.resolve(60.0, 40.0, 20.0)
        assertTrue(host.isNormal(normal))
        assertFalse(host.isNormal(host.emptySample()))
        assertEquals(BlankKind.NORMAL, host.routeKind(60.0, 40.0, 20.0))
        val default = host.defaultSample()
        assertEquals(BLANK_DEFAULT_RIM, default.rimDiameter, 1e-9)
        assertEquals(BlankKind.NORMAL, default.kind)
    }

    @Test
    fun statsKindBucketsRatiosAndOrder() {
        val samples = listOf(
            host.resolve(60.0, 40.0, 20.0),
            host.emptySample()
        )
        val stats = BronzeblankStats()
        assertEquals(1, stats.countByKind(samples, BlankKind.NORMAL))
        assertEquals(0.5, stats.fallbackRatio(samples), 1e-9)
        assertEquals(0.5, stats.normalRatio(samples), 1e-9)
        assertEquals(7, stats.orderedKinds().size)
        assertEquals(BlankKind.NORMAL.label, stats.kindLabel(BlankKind.NORMAL))
    }
}
