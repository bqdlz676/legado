package io.legado.app.core.host.acupointblank

import org.junit.Assert.assertEquals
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
        requireNotNull(result.state.fallbackDose) { "回落剂量不应为空" }
    }

    @Test
    fun emptyState_fieldsPresent() {
        val host = AcupointblankHost()
        val result = host.inspect(BlankSpec(sample(emptyList(), 0.0)))
        requireNotNull(result.state) { "状态结果不应为空" }
        requireNotNull(result.state.normalized) { "归一化序列不应为空" }
        requireNotNull(result.state.kind) { "命中档位不应为空" }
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
}
