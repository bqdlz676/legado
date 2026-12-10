package io.legado.app.core.host.memorialarchform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** form 包测试：覆盖正常折算、边界（0/1/极大/NaN）、非法入参、幂等与空态。 */
class ArchFormHostTest {

    private val host = ArchFormHost()

    @Test
    fun threeBays_returnsOkAndOverallWidth() {
        val result = host.compute(3, 4.0, 0.30)
        assertTrue(result is ArchFormResult.Ok)
        val model = (result as ArchFormResult.Ok).model
        assertEquals(9.6, model.overallWidth, 1e-9)
    }

    @Test
    fun heightWidthRatio_isCorrect() {
        val result = host.compute(3, 4.0, 0.30)
        val model = (result as ArchFormResult.Ok).model
        assertEquals(4.0 / 9.6, model.heightWidthRatio, 1e-9)
    }

    @Test
    fun columnSlenderness_isCorrect() {
        val result = host.compute(3, 4.0, 0.30)
        val model = (result as ArchFormResult.Ok).model
        assertEquals(4.0 / 0.30, model.columnSlenderness, 1e-9)
    }

    @Test
    fun oneBay_minStandard_isOk() {
        val result = host.compute(1, 2.0, 0.20)
        assertTrue(result is ArchFormResult.Ok)
    }

    @Test
    fun nineBays_maxStandard_isOk() {
        val result = host.compute(9, 6.0, 0.40)
        assertTrue(result is ArchFormResult.Ok)
    }

    @Test
    fun zeroBays_returnsInvalidBays() {
        val result = host.compute(0, 4.0, 0.30)
        assertTrue(result is ArchFormResult.Err)
        assertEquals(ArchFormErrorCode.INVALID_BAYS, (result as ArchFormResult.Err).code)
    }

    @Test
    fun negativeBays_returnsInvalidBays() {
        val result = host.compute(-2, 4.0, 0.30)
        assertEquals(ArchFormErrorCode.INVALID_BAYS, (result as ArchFormResult.Err).code)
    }

    @Test
    fun heightNaN_returnsNanInput() {
        val result = host.compute(3, Double.NaN, 0.30)
        assertEquals(ArchFormErrorCode.NAN_INPUT, (result as ArchFormResult.Err).code)
    }

    @Test
    fun diameterNaN_returnsNanInput() {
        val result = host.compute(3, 4.0, Double.NaN)
        assertEquals(ArchFormErrorCode.NAN_INPUT, (result as ArchFormResult.Err).code)
    }

    @Test
    fun zeroDiameter_returnsInvalidDiameter() {
        val result = host.compute(3, 4.0, 0.0)
        assertEquals(ArchFormErrorCode.INVALID_DIAMETER, (result as ArchFormResult.Err).code)
    }

    @Test
    fun negativeHeight_returnsInvalidHeight() {
        val result = host.compute(3, -1.0, 0.30)
        assertEquals(ArchFormErrorCode.INVALID_HEIGHT, (result as ArchFormResult.Err).code)
    }

    @Test
    fun hugeBays_returnsInvalidBays() {
        val result = host.compute(99, 4.0, 0.30)
        assertEquals(ArchFormErrorCode.INVALID_BAYS, (result as ArchFormResult.Err).code)
    }

    @Test
    fun slendernessOverLimit_returnsOutOfRange() {
        // 柱径取下限、檐高取上限，长细比远超常理上限，应回 OUT_OF_RANGE。
        val result = host.compute(3, 30.0, 0.05)
        assertEquals(ArchFormErrorCode.OUT_OF_RANGE, (result as ArchFormResult.Err).code)
    }

    @Test
    fun sameInput_twice_resultsEqual() {
        val first = host.compute(5, 5.0, 0.35)
        val second = host.compute(5, 5.0, 0.35)
        assertEquals(first, second)
    }

    @Test
    fun result_isNeverNull() {
        val result = host.compute(0, Double.NaN, -1.0)
        assertTrue(result != null)
    }

    @Test
    fun validHeightWidthRatio_isPositive() {
        val model = (host.compute(7, 5.5, 0.32) as ArchFormResult.Ok).model
        assertTrue(model.heightWidthRatio > 0.0)
    }

    @Test
    fun errorMessage_isNotBlank() {
        val err = host.compute(0, 4.0, 0.30) as ArchFormResult.Err
        assertTrue(err.message.isNotBlank())
    }

    @Test
    fun stats_emptyList_returnsZeroSummary() {
        val summary = ArchFormStats().summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.meanHeightWidth, 1e-9)
    }

    @Test
    fun report_carries_both_verdicts_and_bayWidth() {
        val report = (host.report(3, 4.0, 0.30) as ReportResult.Ok).report
        assertEquals(ArchFormConstants.BASE_BAY_WIDTH, report.bayWidth, 1e-9)
        assertEquals(HeightVerdict.BROAD, report.heightVerdict)
        assertEquals(SlendernessVerdict.STOUT, report.slendernessVerdict)
    }

    @Test
    fun computeAll_preserves_order_and_length() {
        val inputs = listOf(
            FormInput(3, 4.0, 0.30),
            FormInput(0, 4.0, 0.30)
        )
        val results = host.computeAll(inputs)
        assertEquals(2, results.size)
        assertTrue(results[0] is ArchFormResult.Ok)
        assertTrue(results[1] is ArchFormResult.Err)
    }

    @Test
    fun summarize_counts_success_failed_and_errorCode() {
        val results = host.computeAll(
            listOf(FormInput(3, 4.0, 0.30), FormInput(0, 4.0, 0.30))
        )
        val summary = ArchFormStats().summarize(results)
        assertEquals(2, summary.total)
        assertEquals(1, summary.success)
        assertEquals(1, summary.failed)
        assertEquals(1, summary.errorCodes[ArchFormErrorCode.INVALID_BAYS])
    }

    @Test
    fun summarizeReports_buckets_both_verdicts() {
        val reports = listOf(
            host.report(3, 4.0, 0.30),
            host.report(5, 5.0, 0.35)
        )
        val reportSummary = ArchFormStats().summarizeReports(reports)
        assertEquals(2, reportSummary.success)
        assertEquals(2, reportSummary.heightCounts[HeightVerdict.BROAD])
        assertEquals(2, reportSummary.slendernessCounts.values.sum())
    }

    @Test
    fun diameterOverMax_returnsInvalidDiameter() {
        val result = host.compute(3, 4.0, 2.5)
        assertEquals(ArchFormErrorCode.INVALID_DIAMETER, (result as ArchFormResult.Err).code)
    }

    @Test
    fun heightOverMax_returnsInvalidHeight() {
        val result = host.compute(3, 35.0, 0.30)
        assertEquals(ArchFormErrorCode.INVALID_HEIGHT, (result as ArchFormResult.Err).code)
    }
}
