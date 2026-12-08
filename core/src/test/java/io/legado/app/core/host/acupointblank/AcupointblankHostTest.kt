package io.legado.app.core.host.acupointblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AcupointblankHostTest {

    private fun sample(values: List<Double>, dose: Double): BlankSample =
        BlankSample(values, dose)

    @Test
    fun normalSequence_kindNormal() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.3, 0.5), 2.0)))
        assertEquals(BlankKind.NORMAL, result.state.kind)
        assertEquals(BlankError.OK, result.state.error)
    }

    @Test
    fun emptySequence_kindEmpty() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(emptyList(), 1.0)))
        assertEquals(BlankKind.EMPTY_SEQUENCE, result.state.kind)
        assertEquals(0, result.state.sampleSize)
    }

    @Test
    fun singleReading_kindSingle() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.5), 1.0)))
        assertEquals(BlankKind.SINGLE_READING, result.state.kind)
    }

    @Test
    fun zeroDose_kindZeroDose() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.4, 0.6), 0.0)))
        assertEquals(BlankKind.ZERO_DOSE, result.state.kind)
    }

    @Test
    fun allNan_kindAllNan() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(Double.NaN, Double.NaN), 1.0)))
        assertEquals(BlankKind.ALL_NAN, result.state.kind)
    }

    @Test
    fun extremeHuge_kindHuge() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(1.0, 2e15), 1.0)))
        assertEquals(BlankKind.EXTREME_HUGE, result.state.kind)
    }

    @Test
    fun extremeTiny_kindTiny() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(1.0, 1e-13), 1.0)))
        assertEquals(BlankKind.EXTREME_TINY, result.state.kind)
    }

    @Test
    fun infinity_kindHuge() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(1.0, Double.POSITIVE_INFINITY), 1.0)))
        assertEquals(BlankKind.EXTREME_HUGE, result.state.kind)
    }

    @Test
    fun normalizeNan_replacedByZero() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(Double.NaN, Double.NaN), 1.0)))
        assertEquals(0.0, result.state.normalized.first(), 1e-9)
        assertEquals(2, result.state.normalized.size)
    }

    @Test
    fun hugeClamped_toThreshold() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(1.0, 2e15), 1.0)))
        assertEquals(AcupointblankHost.HUGE, result.state.normalized[1], 1e-9)
    }

    @Test
    fun fallbackDose_notNull() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(emptyList(), Double.NaN)))
        assertNotNull(result.state.fallbackDose)
    }

    @Test
    fun emptyState_fieldsPresent() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(emptyList(), 0.0)))
        assertNotNull(result.state)
        assertNotNull(result.state.normalized)
        assertNotNull(result.state.kind)
    }

    @Test
    fun repeatedInspect_idempotent() {
        val host = AcupointblankHost()
        val spec = BlankSpec(sample(listOf(0.3, 0.5), 2.0))
        val first = host.inspect(spec).state
        val second = host.inspect(spec).state
        assertEquals(first.kind, second.kind)
        assertEquals(first.sampleSize, second.sampleSize)
        assertEquals(first.fallbackDose, second.fallbackDose, 1e-9)
    }

    @Test
    fun reset_restoresEmpty() {
        val host = AcupointblankHost()
        host.inspect(BlankSpec(sample(listOf(0.3, 0.5), 2.0)))
        host.dispatch(AcupointblankAction.Reset)
        assertEquals(0, host.state().sampleSize)
        assertEquals(BlankKind.EMPTY_SEQUENCE, host.state().kind)
    }

    @Test
    fun zeroDose_fallsBackToDefault() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.4, 0.6), 0.0)))
        assertEquals(AcupointblankHost.DEFAULT_DOSE, result.state.fallbackDose, 1e-9)
    }

    @Test
    fun allNan_fallsBackToDefault() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(Double.NaN), 1.0)))
        assertEquals(AcupointblankHost.DEFAULT_DOSE, result.state.fallbackDose, 1e-9)
    }

    @Test
    fun sampleSize_recorded() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.1, 0.2, 0.3), 1.5)))
        assertEquals(3, result.state.sampleSize)
        assertEquals(3, result.state.normalized.size)
    }

    @Test
    fun normalDose_kept() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.3, 0.5), 2.5)))
        assertEquals(2.5, result.state.fallbackDose, 1e-9)
    }

    @Test
    fun `mixed flags count into stats scalars`() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.3, Double.NaN, 2e15, 1e-13, 0.0), 2.0)))
        val s = result.state
        assertEquals(BlankKind.EXTREME_HUGE, s.kind)
        assertEquals(1, s.nanCount)
        assertEquals(1, s.hugeCount)
        assertEquals(1, s.tinyCount)
        assertEquals(1, s.zeroCount)
        assertEquals(4, s.finiteCount)
        assertEquals(1, s.nonFiniteCount)
        assertEquals(4, s.distinctCount)
        assertEquals(0.0, s.normalizedMin, 1e-9)
        assertEquals(1e15, s.normalizedMax, 1e-9)
        assertEquals(1e15, s.normalizedRange, 1e-9)
        val stats = host.stats()
        assertEquals("极巨", stats.kindLabel)
        assertEquals(5, stats.sampleSize)
        assertEquals(5, stats.entryCount)
        assertEquals(true, stats.valid)
        assertEquals("原样保留", stats.doseReasonLabel)
        assertEquals(2.0, stats.fallbackDose, 1e-9)
        assertEquals(5, stats.snapshot().sampleSize)
    }

    @Test
    fun `dose report reason tags each fallback route`() {
        val nanDose = AcupointblankHost()
        val r1 = nanDose.inspect(BlankSpec(sample(listOf(0.3, 0.5), Double.NaN)))
        assertEquals(DoseReason.NON_FINITE, r1.state.doseReport.reason)
        assertEquals(0.0, r1.state.fallbackDose, 1e-9)

        val zeroDose = AcupointblankHost()
        val r2 = zeroDose.inspect(BlankSpec(sample(listOf(0.4, 0.6), 0.0)))
        assertEquals(DoseReason.ZERO_DOSE_FALLBACK, r2.state.doseReport.reason)

        val allNan = AcupointblankHost()
        val r3 = allNan.inspect(BlankSpec(sample(listOf(Double.NaN), 1.0)))
        assertEquals(DoseReason.ALL_NAN_FALLBACK, r3.state.doseReport.reason)
    }

    @Test
    fun `huge threshold equal value clamps to threshold`() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.5, AcupointblankHost.HUGE), 1.0)))
        val entry = result.state.entries[1]
        assertEquals(ValueFlag.HUGE, entry.flag)
        assertEquals(AcupointblankHost.HUGE, entry.cleaned, 1e-9)
        assertEquals(AcupointblankHost.HUGE, result.state.normalizedMax, 1e-9)
    }

    @Test
    fun `tiny threshold equal value keeps original and flags tiny`() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(listOf(0.5, AcupointblankHost.TINY), 1.0)))
        val entry = result.state.entries[1]
        assertEquals(ValueFlag.TINY, entry.flag)
        assertEquals(AcupointblankHost.TINY, entry.cleaned, 1e-12)
        assertEquals(1, result.state.tinyCount)
    }
}
