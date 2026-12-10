package io.legado.app.core.host.ingotblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底宿主测试：六种异常输入各成确定对象，覆盖正常、边界 0/1/极大/NaN、幂等与空态。
 * 断言只用 JUnit4 自带 Assert；不造随机数、不读系统钟。
 */
class IngotBlankHostTest {

    private fun host() = IngotBlankHost()

    private fun assess(d: Double, h: Double, t: Double): IngotBlankResult {
        val state = host().dispatch(IngotBlankAction.Assess(d, h, t))
        val result = when (state) {
            is IngotBlankState.Ready -> state.result
            is IngotBlankState.Degraded -> state.result
            is IngotBlankState.Failed -> state.result
            IngotBlankState.Idle -> error("未进入判定态")
        }
        return result
    }

    @Test
    fun normalInput_readyWithNormalKind() {
        val result = assess(25.0, 6.0, 1.5)
        assertEquals(IngotBlankKind.NORMAL, result.kind)
        assertEquals(IngotBlankStatus.OK, result.status)
        assertEquals(25.0, result.safeDiameterMm, 1.0e-12)
    }

    @Test
    fun emptyDiameter_nanDiameter_rejectedWithFallback() {
        val result = assess(Double.NaN, 6.0, 1.5)
        assertEquals(IngotBlankKind.EMPTY_DIAMETER, result.kind)
        assertEquals(IngotBlankStatus.REJECTED, result.status)
        assertTrue(result.safeDiameterMm > 0.0)
    }

    @Test
    fun zeroThickness_rejectedWithSafeThickness() {
        val result = assess(22.0, 5.0, 0.0)
        assertEquals(IngotBlankKind.ZERO_THICKNESS, result.kind)
        assertEquals(IngotBlankStatus.REJECTED, result.status)
        assertTrue(result.safeThicknessMm > 0.0)
    }

    @Test
    fun negativeHole_rejectedWithSafeHole() {
        val result = assess(22.0, -2.0, 1.2)
        assertEquals(IngotBlankKind.NEGATIVE_HOLE, result.kind)
        assertEquals(IngotBlankStatus.REJECTED, result.status)
        assertTrue(result.safeHoleMm >= 0.0)
    }

    @Test
    fun allNan_rejectedAsWholeBatch() {
        val result = assess(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(IngotBlankKind.ALL_NAN, result.kind)
        assertEquals(IngotBlankStatus.REJECTED, result.status)
        assertTrue(result.safeDiameterMm > 0.0)
        assertTrue(result.safeThicknessMm > 0.0)
    }

    @Test
    fun extremeHuge_degradedAndClamped() {
        val result = assess(1.0e7, 1.0e3, 10.0)
        assertEquals(IngotBlankKind.EXTREME_HUGE, result.kind)
        assertEquals(IngotBlankStatus.DEGRADED, result.status)
        assertTrue(result.safeDiameterMm < 1.0e6)
    }

    @Test
    fun extremeMicro_degradedAndClamped() {
        val result = assess(1.0e-9, 0.1, 0.01)
        assertEquals(IngotBlankKind.EXTREME_MICRO, result.kind)
        assertEquals(IngotBlankStatus.DEGRADED, result.status)
        assertTrue(result.safeDiameterMm > 1.0e-6)
    }

    @Test
    fun fallbackFieldsAreFiniteAndNonZero() {
        val result = assess(Double.NaN, Double.NaN, 0.0)
        assertTrue(result.safeDiameterMm.isFinite())
        assertTrue(result.safeHoleMm.isFinite())
        assertTrue(result.safeThicknessMm.isFinite())
        assertTrue(result.safeDiameterMm > 0.0)
        assertTrue(result.safeThicknessMm > 0.0)
    }

    @Test
    fun noteIsNonEmptyForEveryKind() {
        val cases = listOf(
            Triple(Double.NaN, 6.0, 1.5),
            Triple(22.0, 5.0, 0.0),
            Triple(22.0, -2.0, 1.2),
            Triple(Double.NaN, Double.NaN, Double.NaN),
            Triple(1.0e7, 1.0e3, 10.0),
            Triple(1.0e-9, 0.1, 0.01),
        )
        for (case in cases) {
            assertTrue(assess(case.first, case.second, case.third).note.isNotEmpty())
        }
    }

    @Test
    fun rejectedStatusCarriesB02() {
        val result = assess(22.0, -2.0, 1.2)
        assertEquals("B02", result.status.code)
    }

    @Test
    fun degradedStatusCarriesB01() {
        val result = assess(1.0e7, 1.0e3, 10.0)
        assertEquals("B01", result.status.code)
    }

    @Test
    fun repeatSameAssess_isIdempotent() {
        val h = host()
        val first = h.dispatch(IngotBlankAction.Assess(25.0, 6.0, 1.5))
        val second = h.dispatch(IngotBlankAction.Assess(25.0, 6.0, 1.5))
        val a = (first as IngotBlankState.Ready).result
        val b = (second as IngotBlankState.Ready).result
        assertEquals(a.kind, b.kind)
        assertEquals(a.safeDiameterMm, b.safeDiameterMm, 1.0e-12)
    }

    @Test
    fun reset_returnsToIdleAndFallsBackToNormalKind() {
        val h = host()
        h.dispatch(IngotBlankAction.Assess(Double.NaN, 6.0, 1.5))
        h.dispatch(IngotBlankAction.Reset)
        assertTrue(h.state() is IngotBlankState.Idle)
        assertEquals(IngotBlankKind.NORMAL, h.lastKind())
    }

    @Test
    fun freshHost_emptyStateReportsNormalFallback() {
        val h = host()
        assertTrue(h.state() is IngotBlankState.Idle)
        assertTrue(h.lastResult() == null)
        assertEquals(IngotBlankKind.NORMAL, h.lastKind())
    }

    @Test
    fun unitDiameter_boundaryOne_isNormal() {
        val result = assess(1.0, 0.2, 0.1)
        assertEquals(IngotBlankKind.NORMAL, result.kind)
    }

    @Test
    fun infiniteHole_fallsBackToSafeHole() {
        val result = assess(22.0, Double.POSITIVE_INFINITY, 1.2)
        assertTrue(result.safeHoleMm < result.safeDiameterMm)
        assertTrue(result.safeHoleMm >= 0.0)
    }

    @Test
    fun holeGreaterThanDiameter_fallsBackToSafeHole() {
        val result = assess(10.0, 20.0, 1.0)
        assertTrue(result.safeHoleMm < result.safeDiameterMm)
    }

    @Test
    fun fieldFlags_markInvalidForMissingDiameter() {
        val h = host()
        h.dispatch(IngotBlankAction.Assess(Double.NaN, 6.0, 1.5))
        val flags = h.lastFlags()
        assertFalse(flags.diameterValid)
        assertTrue(flags.holeValid)
        assertTrue(flags.thicknessValid)
    }

    @Test
    fun recoverableOnlyForExtremeKinds() {
        val h = host()
        assertTrue(h.recoverable(IngotBlankKind.EXTREME_HUGE))
        assertTrue(h.recoverable(IngotBlankKind.EXTREME_MICRO))
        assertFalse(h.recoverable(IngotBlankKind.ALL_NAN))
        assertFalse(h.recoverable(IngotBlankKind.NORMAL))
    }

    @Test
    fun auditSumsStatusesAndRecoverable() {
        val h = host()
        val results = listOf(
            assess(25.0, 6.0, 1.5),
            assess(1.0e7, 1.0e3, 10.0),
            assess(Double.NaN, 6.0, 1.5),
        )
        val audit = h.audit(results)
        assertEquals(3, audit.total)
        assertEquals(1, audit.normal)
        assertEquals(1, audit.degraded)
        assertEquals(1, audit.rejected)
        assertEquals(1, audit.recoverable)
    }

    @Test
    fun auditEmptyBatch_allZero() {
        val audit = host().audit(emptyList())
        assertEquals(0, audit.total)
        assertEquals(0, audit.recoverable)
    }

    @Test
    fun lastResultMatchesAssessedState() {
        val h = host()
        val state = h.dispatch(IngotBlankAction.Assess(25.0, 6.0, 1.5))
        val ready = state as IngotBlankState.Ready
        assertEquals(ready.result, h.lastResult())
        assertEquals(IngotBlankKind.NORMAL, h.lastResult()!!.kind)
    }

    @Test
    fun accumulatorRecordsStatusKindAndRecoverable() {
        val acc = IngotBlankStatsAccumulator()
        acc.record(assess(25.0, 6.0, 1.5))
        acc.record(assess(1.0e7, 1.0e3, 10.0))
        acc.record(assess(Double.NaN, 6.0, 1.5))
        val snap = acc.snapshot()
        assertEquals(3, snap.totalCalls)
        assertEquals(1, snap.okCalls)
        assertEquals(1, snap.degradedCalls)
        assertEquals(1, snap.rejectedCalls)
        assertEquals(1, snap.recoverableCount)
        assertEquals(1, snap.normalCount)
        assertEquals(1, snap.extremeHugeCount)
        assertEquals(1, snap.emptyDiameterCount)
        assertEquals("空钱径", snap.lastKindTag)
    }

    @Test
    fun accumulatorResetReturnsEmptyEquivalent() {
        val acc = IngotBlankStatsAccumulator()
        acc.record(assess(25.0, 6.0, 1.5))
        acc.reset()
        assertEquals(IngotBlankStats.Empty, acc.snapshot())
    }

    @Test
    fun normalFlagsAllValid() {
        val h = host()
        h.dispatch(IngotBlankAction.Assess(25.0, 6.0, 1.5))
        val flags = h.lastFlags()
        assertTrue(flags.diameterValid)
        assertTrue(flags.holeValid)
        assertTrue(flags.thicknessValid)
    }
}
