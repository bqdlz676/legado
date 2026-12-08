package io.legado.app.core.host.pulseform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class PulseformHostTest {

    private fun reading(
        site: PulseSite,
        level: PulseLevel,
        value: Double,
        beats: Int,
    ): PulseReading = PulseReading(site, level, value, beats)

    private fun normalSpec(): PulseformSpec = PulseformSpec(
        readings = listOf(
            reading(PulseSite.CUN, PulseLevel.FU, 0.2, 4),
            reading(PulseSite.GUAN, PulseLevel.ZHONG, 0.6, 6),
            reading(PulseSite.CHI, PulseLevel.CHEN, 0.8, 8),
        ),
    )

    @Test
    fun analyzeNormalCase_okAndCount() {
        val host = PulseformHost()
        val result = host.submit(normalSpec())
        assertEquals(PulseformError.OK, result.error)
        assertEquals(3, result.state.readingCount)
    }

    @Test
    fun meanBeats_averageCorrect() {
        val host = PulseformHost()
        val result = host.submit(normalSpec())
        assertEquals(6.0, result.state.meanBeats, 1e-9)
    }

    @Test
    fun siteMeans_distributionCorrect() {
        val host = PulseformHost()
        val result = host.submit(normalSpec())
        assertEquals(0.2, result.state.siteMeanValue[PulseSite.CUN] ?: -1.0, 1e-9)
        assertEquals(0.6, result.state.siteMeanValue[PulseSite.GUAN] ?: -1.0, 1e-9)
        assertEquals(0.8, result.state.siteMeanValue[PulseSite.CHI] ?: -1.0, 1e-9)
    }

    @Test
    fun dominantLevel_picksHighest() {
        val host = PulseformHost()
        val result = host.submit(normalSpec())
        assertEquals(PulseLevel.CHEN, result.state.dominantLevel)
    }

    @Test
    fun emptySequence_returnsEmptyError() {
        val host = PulseformHost()
        val result = host.submit(PulseformSpec(emptyList()))
        assertEquals(PulseformError.EMPTY_SEQUENCE, result.error)
        assertEquals(0, result.state.readingCount)
    }

    @Test
    fun valueAboveUpper_outOfRange() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.FU, 1.2, 5)))
        assertEquals(PulseformError.VALUE_OUT_OF_RANGE, host.submit(spec).error)
    }

    @Test
    fun valueBelowLower_outOfRange() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.FU, -0.1, 5)))
        assertEquals(PulseformError.VALUE_OUT_OF_RANGE, host.submit(spec).error)
    }

    @Test
    fun negativeBeats_beatsNegative() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.FU, 0.5, -1)))
        assertEquals(PulseformError.BEATS_NEGATIVE, host.submit(spec).error)
    }

    @Test
    fun nanValue_nonFinite() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.FU, Double.NaN, 5)))
        assertEquals(PulseformError.NON_FINITE_VALUE, host.submit(spec).error)
    }

    @Test
    fun infinityValue_nonFinite() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.FU, Double.POSITIVE_INFINITY, 5)))
        assertEquals(PulseformError.NON_FINITE_VALUE, host.submit(spec).error)
    }

    @Test
    fun singleReading_validBoundaryOne() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.GUAN, PulseLevel.ZHONG, 0.4, 7)))
        val result = host.submit(spec)
        assertEquals(PulseformError.OK, result.error)
        assertEquals(1, result.state.readingCount)
    }

    @Test
    fun repeatedSubmit_idempotent() {
        val host = PulseformHost()
        val first = host.submit(normalSpec()).state
        val second = host.submit(normalSpec()).state
        assertEquals(first.readingCount, second.readingCount)
        assertEquals(first.meanBeats, second.meanBeats, 1e-9)
        assertEquals(first.dominantLevel, second.dominantLevel)
    }

    @Test
    fun reset_restoresEmpty() {
        val host = PulseformHost()
        host.submit(normalSpec())
        host.dispatch(PulseformAction.Reset)
        assertEquals(0, host.state().readingCount)
        assertFalse(host.stats().valid)
    }

    @Test
    fun invalidState_fieldsNotNull() {
        val host = PulseformHost()
        val result = host.submit(PulseformSpec(emptyList()))
        assertNotNull(result.state)
        assertNotNull(result.state.siteMeanValue)
        assertNotNull(result.state.levelMeanValue)
        assertNotNull(result.state.dominantLevel)
    }

    @Test
    fun lowerBoundZero_valid() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.CHEN, 0.0, 3)))
        assertEquals(PulseformError.OK, host.submit(spec).error)
    }

    @Test
    fun upperBoundOne_valid() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.FU, 1.0, 3)))
        assertEquals(PulseformError.OK, host.submit(spec).error)
    }

    @Test
    fun dispatchAnalyze_matchesSubmit() {
        val host = PulseformHost()
        val direct = host.submit(normalSpec()).state
        val viaDispatch = host.dispatch(PulseformAction.Analyze(normalSpec())).state
        assertEquals(direct.readingCount, viaDispatch.readingCount)
        assertEquals(direct.meanBeats, viaDispatch.meanBeats, 1e-9)
    }

    @Test
    fun `mean beats at lower band boundary four stays mid`() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.FU, 0.5, 4)))
        val result = host.submit(spec)
        assertEquals(4.0, result.state.meanBeats, 1e-9)
        assertEquals(BeatBand.MID, result.state.beatBand)
    }

    @Test
    fun `mean beats at upper band boundary six stays mid`() {
        val host = PulseformHost()
        val spec = PulseformSpec(listOf(reading(PulseSite.CUN, PulseLevel.FU, 0.5, 6)))
        val result = host.submit(spec)
        assertEquals(6.0, result.state.meanBeats, 1e-9)
        assertEquals(BeatBand.MID, result.state.beatBand)
    }
}
