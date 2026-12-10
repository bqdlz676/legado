package io.legado.app.core.host.vatchamberblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：逐场景归一化口径、非空不抛、降级标记、幂等、空态与分场景计数齐套。
 * 兜底口径写死在断言里：限值常数调整必须同步复核这些钳制结果。
 */
class VatChamberBlankHostTest {

    private val host = VatChamberBlankHost()

    @Test
    fun emptyVat_returnsDeterminedObject() {
        val result = host.triage(BlankInput(BlankKind.EMPTY_VAT, 0.0, 0.0, 0.0, 0L))
        assertEquals(BlankKind.EMPTY_VAT, result.kind)
        assertEquals(VatChamberBlankHost.VAT_MIN, result.capacity, 1e-9)
        assertTrue(result.degraded)
        assertEquals(BlankErrorCode.FALLBACK_APPLIED, result.errorCode)
    }

    @Test
    fun zeroFeed_normalizedFeedZero() {
        val result = host.triage(BlankInput(BlankKind.ZERO_FEED, 50.0, 30.0, 0.1, 10L))
        assertEquals(0.0, result.feedKg, 1e-9)
        assertEquals(50.0, result.capacity, 1e-9)
    }

    @Test
    fun negativeRatio_clampedToZero() {
        val result = host.triage(BlankInput(BlankKind.NEGATIVE_RATIO, 50.0, 30.0, -0.2, 10L))
        assertEquals(0.0, result.ratio, 1e-9)
    }

    @Test
    fun allNan_returnsDefaultsNoNull() {
        val result = host.triage(
            BlankInput(BlankKind.ALL_NAN, Double.NaN, Double.NaN, Double.NaN, -1L)
        )
        assertEquals(VatChamberBlankHost.VAT_MIN, result.capacity, 1e-9)
        assertEquals(0.0, result.feedKg, 1e-9)
        assertEquals(0.0, result.ratio, 1e-9)
        assertEquals(0L, result.agingDays)
        assertNotNull(result.note)
    }

    @Test
    fun overMax_clampedToMax() {
        val result = host.triage(
            BlankInput(BlankKind.OVER_MAX, 1.0e9, 1.0e9, 9.0, 99999L)
        )
        assertEquals(VatChamberBlankHost.VAT_MAX, result.capacity, 1e-9)
        assertEquals(VatChamberBlankHost.FEED_MAX, result.feedKg, 1e-9)
        assertEquals(VatChamberBlankHost.RATIO_MAX, result.ratio, 1e-9)
        assertEquals(VatChamberBlankHost.AGING_MAX_DAYS, result.agingDays)
    }

    @Test
    fun underMin_clampedToMin() {
        val result = host.triage(
            BlankInput(BlankKind.UNDER_MIN, -5.0, -3.0, -0.2, -8L)
        )
        assertEquals(VatChamberBlankHost.VAT_MIN, result.capacity, 1e-9)
        assertEquals(0.0, result.feedKg, 1e-9)
        assertEquals(0.0, result.ratio, 1e-9)
        assertEquals(0L, result.agingDays)
    }

    @Test
    fun triage_doesNotThrowForAnyKind() {
        for (kind in BlankKind.values()) {
            val result = host.triage(
                BlankInput(kind, Double.NaN, Double.NaN, Double.NaN, -100L)
            )
            assertNotNull(result)
        }
    }

    @Test
    fun resultFields_neverNull() {
        val result = host.triage(BlankInput(BlankKind.EMPTY_VAT, 1.0, 1.0, 0.1, 5L))
        assertNotNull(result.kind)
        assertNotNull(result.note)
        assertNotNull(result.errorCode)
    }

    @Test
    fun degradedFlag_trueForAllFallbacks() {
        for (kind in BlankKind.values()) {
            val result = host.triage(BlankInput(kind, 10.0, 5.0, 0.1, 10L))
            assertTrue(result.degraded)
        }
    }

    @Test
    fun triage_isIdempotent() {
        val input = BlankInput(BlankKind.OVER_MAX, 1.0e9, 1.0e9, 9.0, 99999L)
        assertEquals(host.triage(input), host.triage(input))
    }

    @Test
    fun statsEmpty_isAllZero() {
        assertEquals(0, VatChamberBlankStats.Empty.processedCount)
        assertEquals(0, VatChamberBlankStats.Empty.degradedCount)
        assertTrue(VatChamberBlankStats.Empty.byKind.isEmpty())
    }

    @Test
    fun statsApply_countsKinds() {
        val first = host.triage(BlankInput(BlankKind.ZERO_FEED, 10.0, 5.0, 0.1, 1L))
        val second = host.triage(BlankInput(BlankKind.NEGATIVE_RATIO, 10.0, 5.0, -0.2, 1L))
        val stats = VatChamberBlankStats.Empty.apply(first).apply(second)
        assertEquals(2, stats.processedCount)
        assertEquals(2, stats.degradedCount)
        assertEquals(1, stats.byKind[BlankKind.ZERO_FEED])
        assertEquals(1, stats.byKind[BlankKind.NEGATIVE_RATIO])
    }

    @Test
    fun overMax_valueBelowMaxUnaffected() {
        val result = host.triage(BlankInput(BlankKind.OVER_MAX, 50.0, 30.0, 0.1, 10L))
        assertEquals(50.0, result.capacity, 1e-9)
        assertEquals(30.0, result.feedKg, 1e-9)
    }

    @Test
    fun underMin_valueAboveMinUnaffected() {
        val result = host.triage(BlankInput(BlankKind.UNDER_MIN, 50.0, 30.0, 0.1, 10L))
        assertEquals(50.0, result.capacity, 1e-9)
        assertEquals(30.0, result.feedKg, 1e-9)
    }

    @Test
    fun allNan_agingDaysZero() {
        val result = host.triage(BlankInput(BlankKind.ALL_NAN, Double.NaN, Double.NaN, Double.NaN, 30L))
        assertEquals(0L, result.agingDays)
    }

    @Test
    fun sixKinds_allProcessedInStats() {
        var stats = VatChamberBlankStats.Empty
        for (kind in BlankKind.values()) {
            val result = host.triage(BlankInput(kind, 10.0, 5.0, 0.1, 10L))
            stats = stats.apply(result)
        }
        assertEquals(6, stats.processedCount)
        assertEquals(6, stats.byKind.size)
    }

    @Test
    fun report_fieldsAllInBounds() {
        for (kind in BlankKind.values()) {
            val result = host.triage(BlankInput(kind, Double.NaN, Double.NaN, Double.NaN, -100L))
            assertTrue(result.report.capacityOk)
            assertTrue(result.report.feedOk)
            assertTrue(result.report.ratioOk)
            assertTrue(result.report.agingOk)
            assertEquals(4, result.report.fieldCount)
        }
    }

    @Test
    fun normalizeAll_emptyReturnsEmpty() {
        assertTrue(host.normalizeAll(emptyList()).isEmpty())
    }

    @Test
    fun summarize_countsDegradedAndKinds() {
        val results = host.normalizeAll(
            listOf(
                BlankInput(BlankKind.ZERO_FEED, 10.0, 5.0, 0.1, 1L),
                BlankInput(BlankKind.OVER_MAX, 1.0e9, 1.0e9, 9.0, 99999L)
            )
        )
        val report = host.summarize(results)
        assertEquals(2, report.processed)
        assertEquals(2, report.degraded)
        assertEquals(0, report.clean)
        assertEquals(2, report.byKind.size)
    }

    @Test
    fun isWithinBounds_trueAfterNormalize() {
        val result = host.triage(BlankInput(BlankKind.OVER_MAX, 1.0e9, 1.0e9, 9.0, 99999L))
        assertTrue(host.isWithinBounds(result))
    }

    @Test
    fun kindSummaries_reportDegradedShare() {
        val results = host.normalizeAll(
            listOf(
                BlankInput(BlankKind.ZERO_FEED, 10.0, 5.0, 0.1, 1L),
                BlankInput(BlankKind.ZERO_FEED, 10.0, 5.0, 0.1, 1L)
            )
        )
        val summaries = host.kindSummaries(results)
        assertEquals(1, summaries.size)
        assertEquals(2, summaries[0].count)
        assertEquals(1.0, summaries[0].degradedShare, 1e-9)
    }

    @Test
    fun normalizeAllIsolatesEachEntryFromBatch() {
        val results = host.normalizeAll(
            listOf(
                BlankInput(BlankKind.OVER_MAX, 1.0e9, 1.0e9, 9.0, 99999L),
                BlankInput(BlankKind.UNDER_MIN, -5.0, -3.0, -0.2, -8L)
            )
        )
        assertEquals(2, results.size)
        assertTrue(results.all { it.report.fieldCount == 4 })
    }

    @Test
    fun statsApplyAccumulatesFullBoundsCount() {
        val first = host.triage(BlankInput(BlankKind.ZERO_FEED, 10.0, 5.0, 0.1, 1L))
        val second = host.triage(BlankInput(BlankKind.NEGATIVE_RATIO, 10.0, 5.0, -0.2, 1L))
        val stats = VatChamberBlankStats.Empty.apply(first).apply(second)
        assertEquals(2, stats.fullBoundsCount)
        assertEquals(2, stats.processedCount)
    }

    @Test
    fun kindSummariesEmptyReturnsEmpty() {
        assertTrue(host.kindSummaries(emptyList()).isEmpty())
    }

    @Test
    fun defaultInputForEveryKindTriageInBounds() {
        for (kind in BlankKind.values()) {
            val result = host.triage(host.defaultInput(kind))
            assertTrue(host.isWithinBounds(result))
        }
    }
}
