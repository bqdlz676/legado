package io.legado.app.core.host.pipebowlform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 斗身形制 Host 测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态与统计口径。
 * 仅做工艺注记口径校验，不涉及任何使用说明。
 */
class PipeBowlFormHostTest {

    private val host = PipeBowlFormHost()
    private val stats = PipeBowlFormStats()

    private val validInput = FormInput(12.0, 30.0, 90.0)

    @Test
    fun normalOkAndPositive() {
        val result = host.evaluate(validInput)
        assertTrue(result.ok)
        assertEquals(FORM_CODE_OK, result.errorCode)
        assertTrue(result.bowlVolumeMl > 0.0)
        assertTrue(result.stemBoreVolumeMl > 0.0)
        assertTrue(result.tobaccoGrams > 0.0)
    }

    @Test
    fun bowlVolumeFormulaMatchesModel() {
        val result = host.evaluate(validInput)
        assertEquals(bowlVolumeMl(12.0, 30.0), result.bowlVolumeMl, 1e-9)
    }

    @Test
    fun tobaccoGramsMatchesDensityFactor() {
        val result = host.evaluate(validInput)
        val expected = result.bowlVolumeMl * FILL_FACTOR * TOBACCO_BULK_DENSITY_G_PER_CM3
        assertEquals(expected, result.tobaccoGrams, 1e-9)
    }

    @Test
    fun diameterBelowMinRejected() {
        val result = host.evaluate(FormInput(7.9, 30.0, 90.0))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_DIAMETER_OUT, result.errorCode)
    }

    @Test
    fun diameterAboveMaxRejected() {
        val result = host.evaluate(FormInput(40.1, 30.0, 90.0))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_DIAMETER_OUT, result.errorCode)
    }

    @Test
    fun depthBelowMinRejected() {
        val result = host.evaluate(FormInput(12.0, 11.9, 90.0))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_DEPTH_OUT, result.errorCode)
    }

    @Test
    fun depthAboveMaxRejected() {
        val result = host.evaluate(FormInput(12.0, 70.1, 90.0))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_DEPTH_OUT, result.errorCode)
    }

    @Test
    fun stemBelowMinRejected() {
        val result = host.evaluate(FormInput(12.0, 30.0, 19.9))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_STEM_OUT, result.errorCode)
    }

    @Test
    fun stemAboveMaxRejected() {
        val result = host.evaluate(FormInput(12.0, 30.0, 180.1))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_STEM_OUT, result.errorCode)
    }

    @Test
    fun nanRejected() {
        val result = host.evaluate(FormInput(Double.NaN, 30.0, 90.0))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_NON_FINITE, result.errorCode)
    }

    @Test
    fun infiniteRejected() {
        val result = host.evaluate(FormInput(12.0, Double.POSITIVE_INFINITY, 90.0))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_NON_FINITE, result.errorCode)
    }

    @Test
    fun zeroDiameterRejected() {
        val result = host.evaluate(FormInput(0.0, 30.0, 90.0))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_DIAMETER_OUT, result.errorCode)
    }

    @Test
    fun negativeStemRejected() {
        val result = host.evaluate(FormInput(12.0, 30.0, -5.0))
        assertTrue(!result.ok)
        assertEquals(FORM_CODE_STEM_OUT, result.errorCode)
    }

    @Test
    fun idempotentTwiceEqual() {
        assertTrue(host.evaluateTwiceEqual(validInput))
        assertTrue(host.evaluateTwiceEqual(FormInput(0.0, 0.0, 0.0)))
    }

    @Test
    fun evaluateAllKeepsOrderAndInvalid() {
        val inputs = listOf(validInput, FormInput(1.0, 1.0, 1.0))
        val results = host.evaluateAll(inputs)
        assertEquals(2, results.size)
        assertTrue(results[0].ok)
        assertTrue(!results[1].ok)
    }

    @Test
    fun statsValidRatioAndTotals() {
        val inputs = listOf(validInput, FormInput(1.0, 1.0, 1.0))
        val results = host.evaluateAll(inputs)
        val summary = stats.summarize(results, inputs)
        assertEquals(2, summary.total)
        assertEquals(1, summary.valid)
        assertEquals(1, summary.invalid)
        assertEquals(0.5, stats.validRatio(summary), 1e-9)
        assertTrue(summary.totalTobaccoGrams > 0.0)
    }

    @Test
    fun stemBoreVolumePositiveForValid() {
        val result = host.evaluate(validInput)
        assertEquals(
            stemBoreVolumeMl(12.0, 90.0),
            result.stemBoreVolumeMl,
            1e-9
        )
    }

    @Test
    fun statsEmptyBatchDeterministic() {
        val summary = stats.summarize(emptyList(), emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, stats.validRatio(summary), 1e-9)
        assertEquals(0.0, stats.averageTobaccoGrams(summary), 1e-9)
    }
}
