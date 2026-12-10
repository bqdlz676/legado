package io.legado.app.core.host.weighbeamstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * step 包测试：五阶落阶、边界归属写死对照、非法入参、幂等、空态。
 */
class WeighBeamStepHostTest {

    private val host = WeighBeamStepHost()

    @Test
    fun boundary_100Grams_belongsToCoarse() {
        val model = host.classify(STEP_BOUND_COARSE)
        assertEquals(STEP_LEVEL_COARSE, model.level)
    }

    @Test
    fun coarse_largeResolution_staysCoarse() {
        assertEquals(STEP_LEVEL_COARSE, host.classify(500.0).level)
    }

    @Test
    fun boundary_10Grams_belongsToRough() {
        val model = host.classify(STEP_BOUND_ROUGH)
        assertEquals(STEP_LEVEL_ROUGH, model.level)
    }

    @Test
    fun rough_midResolution_staysRough() {
        assertEquals(STEP_LEVEL_ROUGH, host.classify(40.0).level)
    }

    @Test
    fun boundary_1Gram_belongsToFair() {
        val model = host.classify(STEP_BOUND_FAIR)
        assertEquals(STEP_LEVEL_FAIR, model.level)
    }

    @Test
    fun fair_midResolution_staysFair() {
        assertEquals(STEP_LEVEL_FAIR, host.classify(5.0).level)
    }

    @Test
    fun boundary_01Gram_belongsToFine() {
        val model = host.classify(STEP_BOUND_FINE)
        assertEquals(STEP_LEVEL_FINE, model.level)
    }

    @Test
    fun fine_midResolution_staysFine() {
        assertEquals(STEP_LEVEL_FINE, host.classify(0.5).level)
    }

    @Test
    fun precise_tinyResolution_belongsToPrecise() {
        assertEquals(STEP_LEVEL_PRECISE, host.classify(0.01).level)
    }

    @Test
    fun zeroResolution_isInvalid() {
        assertTrue(host.classify(0.0).isValid.not())
    }

    @Test
    fun nanResolution_isInvalid() {
        val model = host.classify(Double.NaN)
        assertEquals(STEP_CODE_INVALID, model.code)
    }

    @Test
    fun negativeResolution_isInvalid() {
        assertTrue(host.classify(-2.0).isValid.not())
    }

    @Test
    fun finer_aSmallerResolution_isFiner() {
        assertEquals(1, host.finer(0.1, 10.0))
        assertEquals(-1, host.finer(10.0, 0.1))
        assertEquals(0, host.finer(1.0, 1.0))
    }

    @Test
    fun stepUp_fromRough_reachesCoarse() {
        assertEquals(STEP_LEVEL_COARSE, host.stepUp(STEP_LEVEL_ROUGH))
    }

    @Test
    fun stepDown_fromCoarse_reachesRough() {
        assertEquals(STEP_LEVEL_ROUGH, host.stepDown(STEP_LEVEL_COARSE))
    }

    @Test
    fun idempotent_classifyTwiceEqual() {
        assertEquals(host.classify(3.3), host.classify(3.3))
    }

    @Test
    fun stats_emptyList_isZeroStats() {
        val stats = summarizeStep(emptyList())
        assertEquals(0, stats.total)
        assertEquals(-1, stats.dominantLevel)
    }

    @Test
    fun stats_countsPerLevel() {
        val models = host.classifyAll(listOf(500.0, 40.0, 5.0, 0.5, 0.01))
        val stats = summarizeStep(models)
        assertEquals(5, stats.validCount)
        assertEquals(1, stats.levelCounts[STEP_LEVEL_COARSE])
        assertEquals(1, stats.levelCounts[STEP_LEVEL_PRECISE])
    }

    @Test
    fun boundaryValues_doNotLeakToHigherLevel() {
        assertTrue(host.classify(100.0).level != STEP_LEVEL_ROUGH)
        assertTrue(host.classify(10.0).level != STEP_LEVEL_FAIR)
        assertTrue(host.classify(1.0).level != STEP_LEVEL_FINE)
        assertTrue(host.classify(0.1).level != STEP_LEVEL_PRECISE)
    }
}
