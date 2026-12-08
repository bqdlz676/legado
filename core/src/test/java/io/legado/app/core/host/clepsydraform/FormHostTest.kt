package io.legado.app.core.host.clepsydraform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 漏刻形制测试：正常、边界、非法入参、幂等、空态、错误兜底逐条覆盖。 */
class FormHostTest {

    private val host = FormHost()
    private val stats = FormStats()

    private fun okInput() = FormInput(diameter = 2.0, height = 1.0, orifice = 0.2, divisions = 10)

    @Test
    fun normal_ok_fields_positive() {
        val r = host.evaluate(okInput())
        assertEquals(FormCode.OK, r.code)
        assertTrue(r.effluxVelocity > 0.0)
        assertTrue(r.flowRate > 0.0)
        assertTrue(r.fullDrainSeconds > 0.0)
        assertTrue(r.vesselVolume > 0.0)
    }

    @Test
    fun spacing_equals_height_divisions() {
        val r = host.evaluate(okInput())
        assertEquals(0.1, r.graduationSpacing, 1e-9)
        assertEquals(10, r.divisionCount)
    }

    @Test
    fun vessel_volume_formula() {
        val r = host.evaluate(okInput())
        // 圆柱体积 π/4 D²H：D=2、H=1 时截面为 π，体积为 π。
        assertEquals(Math.PI, r.vesselVolume, 1e-9)
    }

    @Test
    fun orifice_zero_returns_code_no_exception() {
        val r = host.evaluate(okInput().copy(orifice = 0.0))
        assertEquals(FormCode.ERR_ORIFICE_ZERO, r.code)
        assertEquals(0.0, r.fullDrainSeconds, 1e-9)
    }

    @Test
    fun diameter_zero_error() {
        val r = host.evaluate(okInput().copy(diameter = 0.0))
        assertEquals(FormCode.ERR_DIAMETER, r.code)
    }

    @Test
    fun diameter_negative_error() {
        val r = host.evaluate(okInput().copy(diameter = -1.0))
        assertEquals(FormCode.ERR_DIAMETER, r.code)
    }

    @Test
    fun height_zero_error() {
        val r = host.evaluate(okInput().copy(height = 0.0))
        assertEquals(FormCode.ERR_HEIGHT, r.code)
    }

    @Test
    fun height_negative_error() {
        val r = host.evaluate(okInput().copy(height = -0.5))
        assertEquals(FormCode.ERR_HEIGHT, r.code)
    }

    @Test
    fun orifice_too_big_error() {
        val r = host.evaluate(okInput().copy(orifice = 5.0))
        assertEquals(FormCode.ERR_ORIFICE_TOO_BIG, r.code)
    }

    @Test
    fun diameter_nan_error() {
        val r = host.evaluate(okInput().copy(diameter = Double.NaN))
        assertEquals(FormCode.ERR_NON_FINITE, r.code)
    }

    @Test
    fun orifice_infinite_error() {
        val r = host.evaluate(okInput().copy(orifice = Double.POSITIVE_INFINITY))
        assertEquals(FormCode.ERR_NON_FINITE, r.code)
    }

    @Test
    fun divisions_zero_error() {
        val r = host.evaluate(okInput().copy(divisions = 0))
        assertEquals(FormCode.ERR_DIVISIONS, r.code)
    }

    @Test
    fun divisions_over_max_error() {
        val r = host.evaluate(okInput().copy(divisions = FormBoundary.MAX_DIVISIONS + 1))
        assertEquals(FormCode.ERR_DIVISIONS, r.code)
    }

    @Test
    fun huge_finite_input_accepted() {
        val r = host.evaluate(FormInput(diameter = 1e6, height = 1e6, orifice = 100.0, divisions = 128))
        assertEquals(FormCode.OK, r.code)
        assertTrue(r.vesselVolume.isFinite())
    }

    @Test
    fun evaluate_idempotent_same_result() {
        val first = host.evaluate(okInput())
        val second = host.evaluate(okInput())
        assertEquals(first.fullDrainSeconds, second.fullDrainSeconds, 1e-12)
        assertEquals(first.divisionCount, second.divisionCount)
    }

    @Test
    fun failed_result_fields_nonnull_zero() {
        val r = host.evaluate(okInput().copy(orifice = 0.0))
        assertNotNull(r.notes)
        assertEquals(0.0, r.flowRate, 1e-9)
        assertEquals(0.0, r.graduationSpacing, 1e-9)
    }

    @Test
    fun graduations_count_matches() {
        val r = host.evaluate(okInput())
        val list = host.graduations(r, 1.0)
        assertEquals(11, list.size)
        assertEquals(0.0, list.first().heightFromBottom, 1e-9)
        assertEquals(1.0, list.last().heightFromBottom, 1e-9)
    }

    @Test
    fun graduations_empty_on_failure() {
        val r = host.evaluate(okInput().copy(orifice = 0.0))
        assertTrue(host.graduations(r, 1.0).isEmpty())
    }

    @Test
    fun stats_report_normal_has_band() {
        val r = host.evaluate(okInput())
        val report = stats.report(r)
        assertTrue(report.diagnostics.isNotEmpty())
        assertTrue(report.orificeFraction in 0.0..1.0)
    }

    @Test
    fun stats_failed_report_unknown() {
        val r = host.evaluate(okInput().copy(height = -1.0))
        val report = stats.report(r)
        assertEquals(DrainBand.UNKNOWN, report.band)
        assertEquals(0.0, report.relativeIntensity, 1e-9)
    }

    @Test
    fun stats_safe_ratio_no_nan_on_zero_volume() {
        val r = host.evaluate(okInput().copy(orifice = 0.0))
        val report = stats.report(r)
        assertTrue(report.orificeFraction.isFinite())
        assertTrue(report.volumePerGraduation.isFinite())
    }

    @Test
    fun checkpoints_four_fractions_and_empty_on_failure() {
        val r = host.evaluate(okInput())
        val cps = host.checkpoints(r, 1.0)
        assertEquals(4, cps.size)
        assertEquals(0.25, cps[0].fraction, 1e-9)
        assertEquals(0.75, cps[0].remainingHeight, 1e-9)
        val bad = host.evaluate(okInput().copy(orifice = 0.0))
        assertTrue(host.checkpoints(bad, 1.0).isEmpty())
    }

    @Test
    fun vessel_radius_half_diameter_zero_when_nonpositive() {
        assertEquals(1.0, host.vesselRadius(2.0), 1e-9)
        assertEquals(0.0, host.vesselRadius(0.0), 1e-9)
    }

    @Test
    fun last_graduation_drop_to_start() {
        val r = host.evaluate(okInput())
        val list = host.graduations(r, 1.0)
        assertEquals(0.0, list.last().dropFromStart, 1e-9)
    }

    @Test
    fun report_volume_per_graduation_ratio_margin_drop() {
        val report = stats.report(host.evaluate(okInput()))
        assertEquals(Math.PI / 10.0, report.volumePerGraduation, 1e-9)
        assertEquals(0.1, report.diameterRatio, 1e-9)
        assertEquals(0.9, report.craftMargin, 1e-9)
        assertTrue(report.heightDropPerSecond.isFinite())
    }

    private fun manualResult(drain: Double, divisions: Int, orificeArea: Double, vesselArea: Double) =
        FormResult(
            code = FormCode.OK,
            effluxVelocity = 1.0,
            orificeArea = orificeArea,
            vesselArea = vesselArea,
            vesselVolume = 1.0,
            flowRate = 1.0,
            fullDrainSeconds = drain,
            graduationSpacing = 0.1,
            divisionCount = divisions,
            notes = emptyList()
        )

    @Test
    fun drain_band_medium_long_unknown() {
        assertEquals(DrainBand.MEDIUM, stats.report(manualResult(10000.0, 10, 0.01, Math.PI)).band)
        assertEquals(DrainBand.LONG, stats.report(manualResult(100000.0, 10, 0.01, Math.PI)).band)
        assertEquals(DrainBand.UNKNOWN, stats.report(manualResult(0.0, 10, 0.01, Math.PI)).band)
    }

    @Test
    fun oversized_orifice_and_dense_divisions_flags() {
        val report = stats.report(manualResult(100.0, 1000, 0.5, 1.0))
        assertTrue(report.orificeOversized)
        assertTrue(report.divisionsDense)
    }

    @Test
    fun collect_diagnostics_merges_reports() {
        val a = stats.report(manualResult(100000.0, 10, 0.01, Math.PI))
        val b = stats.report(manualResult(100.0, 10, 0.01, Math.PI))
        assertEquals(a.diagnostics.size + b.diagnostics.size, stats.collectDiagnostics(listOf(a, b)).size)
    }
}
