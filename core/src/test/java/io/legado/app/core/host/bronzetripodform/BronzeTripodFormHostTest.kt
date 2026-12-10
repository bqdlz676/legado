package io.legado.app.core.host.bronzetripodform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * form 包测试：正常、边界（0/1/极大/NaN）、非法入参、幂等、空态、等值归属。
 */
class BronzeTripodFormHostTest {

    private val host = BronzeTripodFormHost()

    @Test
    fun normalCompute_returnsValidCode() {
        val model = host.compute(200.0, 160.0, 2)
        assertEquals(FORM_CODE_OK, model.code)
        assertTrue(model.isValid)
    }

    @Test
    fun normal_volumeIsPositive() {
        val model = host.compute(200.0, 160.0, 2)
        assertTrue(model.volumeMm3 > 0.0)
    }

    @Test
    fun normal_centerGravityWithinBody() {
        val model = host.compute(200.0, 160.0, 2)
        assertTrue(model.centerGravityMm > 0.0)
        assertTrue(model.centerGravityMm < model.heightMm)
    }

    @Test
    fun normal_loadMarginIsFinite() {
        val model = host.compute(200.0, 160.0, 2)
        assertTrue(model.loadMarginKg.isFinite())
    }

    @Test
    fun zeroHeight_returnsHeightInvalid() {
        val model = host.compute(0.0, 160.0, 2)
        assertEquals(FORM_CODE_HEIGHT_INVALID, model.code)
    }

    @Test
    fun zeroMouth_returnsMouthInvalid() {
        val model = host.compute(200.0, 0.0, 2)
        assertEquals(FORM_CODE_MOUTH_INVALID, model.code)
    }

    @Test
    fun negativeEars_returnsEarsInvalid() {
        val model = host.compute(200.0, 160.0, -1)
        assertEquals(FORM_CODE_EARS_INVALID, model.code)
    }

    @Test
    fun nanHeight_returnsNonFinite() {
        val model = host.compute(Double.NaN, 160.0, 2)
        assertEquals(FORM_CODE_NON_FINITE, model.code)
    }

    @Test
    fun infiniteMouth_returnsNonFinite() {
        val model = host.compute(200.0, Double.POSITIVE_INFINITY, 2)
        assertEquals(FORM_CODE_NON_FINITE, model.code)
    }

    @Test
    fun oversizeHeight_returnsOversize() {
        val model = host.compute(FORM_MAX_HEIGHT_MM + 1.0, 160.0, 2)
        assertEquals(FORM_CODE_OVERSIZE, model.code)
    }

    @Test
    fun tinyHeight_returnsUndersize() {
        val model = host.compute(FORM_MIN_HEIGHT_MM / 2.0, 160.0, 2)
        assertEquals(FORM_CODE_UNDERSIZE, model.code)
    }

    @Test
    fun idempotent_repeatedCallsProduceEqualModel() {
        val first = host.compute(200.0, 160.0, 2)
        val second = host.compute(200.0, 160.0, 2)
        assertEquals(first, second)
    }

    @Test
    fun stats_emptyList_isZeroStats() {
        val stats = summarizeForm(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.avgVolumeMm3, 1e-9)
    }

    @Test
    fun stats_validSample_countsValidAndAverage() {
        val models = host.computeAll(
            listOf(
                Triple(200.0, 160.0, 2),
                Triple(180.0, 150.0, 2),
            ),
        )
        val stats = summarizeForm(models)
        assertEquals(2, stats.validCount)
        assertTrue(stats.avgVolumeMm3 > 0.0)
        assertEquals(1.0, stats.marginPassRate, 1e-9)
    }

    @Test
    fun negativeMouth_returnsMouthInvalid() {
        val model = host.compute(200.0, -30.0, 2)
        assertEquals(FORM_CODE_MOUTH_INVALID, model.code)
    }

    @Test
    fun boundary_heightOneMillimeter_isValid() {
        val model = host.compute(1.0, 100.0, 2)
        assertEquals(FORM_CODE_OK, model.code)
    }

    @Test
    fun stats_badSample_isCountedInBreakdown() {
        val models = host.computeAll(
            listOf(
                Triple(200.0, 160.0, 2),
                Triple(-1.0, 160.0, 2),
            ),
        )
        val stats = summarizeForm(models)
        assertEquals(2, stats.total)
        assertEquals(1, stats.invalidCount)
        assertTrue(stats.codeBreakdown.containsKey(FORM_CODE_HEIGHT_INVALID))
    }
}
