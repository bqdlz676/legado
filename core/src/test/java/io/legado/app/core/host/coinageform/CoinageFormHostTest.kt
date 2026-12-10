package io.legado.app.core.host.coinageform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 钱形几何宿主测试：覆盖正常例、边界 0/1/极大/NaN、非法入参、幂等、空态与等值归属。
 * 断言只用 JUnit4 自带 Assert；不造随机数、不读系统钟。
 */
class CoinageFormHostTest {

    private fun host() = CoinageFormHost(CoinageFormSpec(0.0, 0.0, 0.0))

    @Test
    fun normalMeasure_bronzeCoins_returnsReadyWithPositiveWeight() {
        val state = host().dispatch(CoinageFormAction.Measure(25.0, 6.0, 1.5))
        assertTrue(state is CoinageFormState.Ready)
        val result = (state as CoinageFormState.Ready).result
        assertEquals(CoinageMaterial.BRONZE, result.material)
        assertTrue(result.weightG > 0.0)
        assertTrue(result.areaMm2 > 0.0)
        assertEquals(CoinageFormError.OK, result.error)
    }

    @Test
    fun areaEqualsOuterCircleMinusHoleCircle() {
        val state = host().dispatch(CoinageFormAction.Measure(20.0, 5.0, 1.0))
        val result = (state as CoinageFormState.Ready).result
        val expected = PI / 4.0 * (20.0 * 20.0 - 5.0 * 5.0)
        assertEquals(expected, result.areaMm2, 1.0e-9)
    }

    @Test
    fun perimeterEqualsPiTimesDiameter() {
        val state = host().dispatch(CoinageFormAction.Measure(22.0, 5.0, 1.2))
        val result = (state as CoinageFormState.Ready).result
        assertEquals(PI * 22.0, result.outerPerimeterMm, 1.0e-9)
        assertEquals(PI * 5.0, result.innerPerimeterMm, 1.0e-9)
    }

    @Test
    fun holeRatioEqualsHoleOverDiameter() {
        val state = host().dispatch(CoinageFormAction.Measure(24.0, 8.0, 1.4))
        val result = (state as CoinageFormState.Ready).result
        assertEquals(8.0 / 24.0, result.holeRatio, 1.0e-9)
    }

    @Test
    fun diameterZero_failsWithCodeF02() {
        val state = host().dispatch(CoinageFormAction.Measure(0.0, 4.0, 1.0))
        assertTrue(state is CoinageFormState.Failed)
        assertEquals(CoinageFormError.E_DIAMETER_NON_POSITIVE, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun diameterNegative_failsWithCodeF02() {
        val state = host().dispatch(CoinageFormAction.Measure(-3.0, 4.0, 1.0))
        assertEquals(CoinageFormError.E_DIAMETER_NON_POSITIVE, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun holeNegative_failsWithCodeF03() {
        val state = host().dispatch(CoinageFormAction.Measure(22.0, -1.0, 1.0))
        assertEquals(CoinageFormError.E_HOLE_NEGATIVE, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun holeEqualsDiameter_failsWithCodeF04() {
        val state = host().dispatch(CoinageFormAction.Measure(20.0, 20.0, 1.0))
        assertEquals(CoinageFormError.E_HOLE_GE_DIAMETER, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun holeGreaterThanDiameter_failsWithCodeF04() {
        val state = host().dispatch(CoinageFormAction.Measure(18.0, 20.0, 1.0))
        assertEquals(CoinageFormError.E_HOLE_GE_DIAMETER, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun thicknessZero_failsWithCodeF05() {
        val state = host().dispatch(CoinageFormAction.Measure(22.0, 5.0, 0.0))
        assertEquals(CoinageFormError.E_THICKNESS_NON_POSITIVE, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun thicknessNegative_failsWithCodeF05() {
        val state = host().dispatch(CoinageFormAction.Measure(22.0, 5.0, -0.5))
        assertEquals(CoinageFormError.E_THICKNESS_NON_POSITIVE, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun nanDiameter_failsWithCodeF01() {
        val state = host().dispatch(CoinageFormAction.Measure(Double.NaN, 5.0, 1.0))
        assertEquals(CoinageFormError.E_DIM_NON_FINITE, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun infiniteDiameter_failsWithCodeF01() {
        val state = host().dispatch(
            CoinageFormAction.Measure(Double.POSITIVE_INFINITY, 5.0, 1.0)
        )
        assertEquals(CoinageFormError.E_DIM_NON_FINITE, (state as CoinageFormState.Failed).error)
    }

    @Test
    fun hugeFiniteDiameter_stillReadyWithoutCrash() {
        val state = host().dispatch(CoinageFormAction.Measure(1.0e5, 1.0e3, 10.0))
        assertTrue(state is CoinageFormState.Ready)
        assertTrue((state as CoinageFormState.Ready).result.weightG > 0.0)
    }

    @Test
    fun unitDiameter_boundaryOne_isReady() {
        val state = host().dispatch(CoinageFormAction.Measure(1.0, 0.2, 0.1))
        assertTrue(state is CoinageFormState.Ready)
    }

    @Test
    fun repeatSameMeasure_isIdempotent() {
        val h = host()
        val first = h.dispatch(CoinageFormAction.Measure(23.0, 6.0, 1.3))
        val second = h.dispatch(CoinageFormAction.Measure(23.0, 6.0, 1.3))
        val a = (first as CoinageFormState.Ready).result
        val b = (second as CoinageFormState.Ready).result
        assertEquals(a.weightG, b.weightG, 1.0e-12)
        assertEquals(a.areaMm2, b.areaMm2, 1.0e-12)
    }

    @Test
    fun reset_returnsToIdleAndClearsWeight() {
        val h = host()
        h.dispatch(CoinageFormAction.Measure(23.0, 6.0, 1.3))
        h.dispatch(CoinageFormAction.Reset)
        assertTrue(h.state() is CoinageFormState.Idle)
        assertEquals(0.0, h.lastWeightG(), 1.0e-12)
    }

    @Test
    fun freshHost_emptyStateReportsZeroWeight() {
        val h = host()
        assertTrue(h.state() is CoinageFormState.Idle)
        assertEquals(0.0, h.lastWeightG(), 1.0e-12)
        assertTrue(h.lastResult() == null)
    }

    @Test
    fun thickBoundary_equalValueOwnsThickProfile() {
        // 厚径比恰为 0.12：等值归厚型，边界含入上阶。
        val state = host().dispatch(CoinageFormAction.Measure(20.0, 5.0, 2.4))
        val result = (state as CoinageFormState.Ready).result
        assertEquals(CoinageFormProfile.THICK, result.profile)
    }

    @Test
    fun regularBoundary_equalValueOwnsRegularProfile() {
        // 厚径比恰为 0.07：等值归常规，不归薄型。
        val state = host().dispatch(CoinageFormAction.Measure(20.0, 5.0, 1.4))
        val result = (state as CoinageFormState.Ready).result
        assertEquals(CoinageFormProfile.REGULAR, result.profile)
    }

    @Test
    fun weightBand_isSymmetricAroundEstimate() {
        val h = host()
        val state = h.dispatch(CoinageFormAction.Measure(25.0, 6.0, 1.5))
        val result = (state as CoinageFormState.Ready).result
        val (low, high) = h.weightBand(result)
        assertTrue(low < result.weightG)
        assertTrue(high > result.weightG)
    }

    @Test
    fun compare_marksHeavierWhenBaseWeightGreater() {
        val h = host()
        h.dispatch(CoinageFormAction.Measure(26.0, 6.0, 1.6))
        val other = (host().dispatch(CoinageFormAction.Measure(20.0, 5.0, 1.0))
                as CoinageFormState.Ready).result
        val comparison = h.compare(other)
        assertNotNull(comparison)
        assertTrue(comparison!!.heavier)
        assertTrue(comparison.deltaG > 0.0)
    }

    @Test
    fun compare_equalWeights_notHeavier() {
        val h = host()
        h.dispatch(CoinageFormAction.Measure(20.0, 5.0, 1.0))
        val other = (host().dispatch(CoinageFormAction.Measure(20.0, 5.0, 1.0))
                as CoinageFormState.Ready).result
        val comparison = h.compare(other)
        assertNotNull(comparison)
        assertFalse(comparison!!.heavier)
        assertEquals(0.0, comparison.deltaG, 1.0e-12)
    }

    @Test
    fun thinProfileAreaCm2AndThicknessRatio() {
        val state = host().dispatch(CoinageFormAction.Measure(20.0, 5.0, 1.0))
        val result = (state as CoinageFormState.Ready).result
        assertEquals(CoinageFormProfile.THIN, result.profile)
        assertEquals(result.areaMm2 * 0.01, result.areaCm2, 1.0e-9)
        assertEquals(1.0 / 20.0, result.thicknessRatio, 1.0e-9)
    }

    @Test
    fun weightBandConcreteMargins() {
        val h = host()
        val result = (h.dispatch(CoinageFormAction.Measure(25.0, 6.0, 1.5))
                as CoinageFormState.Ready).result
        val (low, high) = h.weightBand(result)
        assertEquals(result.weightG * 0.92, low, 1.0e-9)
        assertEquals(result.weightG * 1.08, high, 1.0e-9)
    }

    @Test
    fun compareNullWithoutLastResultAndLighterMarksFalse() {
        val fresh = host()
        assertEquals(null, fresh.compare((host().dispatch(CoinageFormAction.Measure(20.0, 5.0, 1.0))
                as CoinageFormState.Ready).result))
        val h = host()
        h.dispatch(CoinageFormAction.Measure(20.0, 5.0, 1.0))
        val other = (host().dispatch(CoinageFormAction.Measure(26.0, 6.0, 1.6))
                as CoinageFormState.Ready).result
        val comparison = h.compare(other)
        assertNotNull(comparison)
        assertFalse(comparison!!.heavier)
        assertTrue(comparison.deltaG < 0.0)
    }

    @Test
    fun accumulatorRecordsOkFailMaterialProfileAndSnapshot() {
        val acc = CoinageFormStatsAccumulator()
        val ok = (host().dispatch(CoinageFormAction.Measure(25.0, 6.0, 1.5))
                as CoinageFormState.Ready).result
        acc.record(ok)
        acc.recordFail(CoinageFormError.E_DIM_NON_FINITE)
        val snap = acc.snapshot()
        assertEquals(2, snap.totalCalls)
        assertEquals(1, snap.okCalls)
        assertEquals(1, snap.failCalls)
        assertEquals("F01", snap.lastErrorCode)
        assertTrue(snap.lastWeightG > 0.0)
        assertEquals(1, snap.bronzeCount)
        assertEquals(1, snap.thinCount)
    }

    @Test
    fun accumulatorResetAndEmptySnapshotZero() {
        val acc = CoinageFormStatsAccumulator()
        acc.record((host().dispatch(CoinageFormAction.Measure(25.0, 6.0, 1.5))
                as CoinageFormState.Ready).result)
        acc.reset()
        assertTrue(acc.snapshot().totalCalls == 0)
        assertTrue(CoinageFormStats.Empty.snapshot().failCalls == 0)
    }
}
