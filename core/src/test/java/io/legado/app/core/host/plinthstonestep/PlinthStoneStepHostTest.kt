package io.legado.app.core.host.plinthstonestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** step 包测试：覆盖五阶标准归属、偶数向下归并、边界、非法入参与幂等。 */
class PlinthStoneStepHostTest {

    private val host = PlinthStoneStepHost()

    @Test
    fun oneBay_fallsToOneTier() {
        val model = (host.classify(1) as StepResult.Ok).model
        assertEquals(StepTier.ONE, model.tier)
    }

    @Test
    fun threeBays_fallsToThreeTier() {
        val model = (host.classify(3) as StepResult.Ok).model
        assertEquals(StepTier.THREE, model.tier)
    }

    @Test
    fun fiveBays_fallsToFiveTier() {
        val model = (host.classify(5) as StepResult.Ok).model
        assertEquals(StepTier.FIVE, model.tier)
    }

    @Test
    fun sevenBays_fallsToSevenTier() {
        val model = (host.classify(7) as StepResult.Ok).model
        assertEquals(StepTier.SEVEN, model.tier)
    }

    @Test
    fun nineBays_fallsToNineTier() {
        val model = (host.classify(9) as StepResult.Ok).model
        assertEquals(StepTier.NINE, model.tier)
    }

    @Test
    fun twoBays_mergesDownToOneTier() {
        val model = (host.classify(2) as StepResult.Ok).model
        assertEquals(StepTier.ONE, model.tier)
        assertEquals(1, model.standardBays)
    }

    @Test
    fun fourBays_mergesDownToThreeTier() {
        val model = (host.classify(4) as StepResult.Ok).model
        assertEquals(StepTier.THREE, model.tier)
    }

    @Test
    fun sixBays_mergesDownToFiveTier() {
        val model = (host.classify(6) as StepResult.Ok).model
        assertEquals(StepTier.FIVE, model.tier)
    }

    @Test
    fun eightBays_mergesDownToSevenTier() {
        val model = (host.classify(8) as StepResult.Ok).model
        assertEquals(StepTier.SEVEN, model.tier)
    }

    @Test
    fun zeroBays_returnsInvalidBays() {
        val err = host.classify(0) as StepResult.Err
        assertEquals(StepErrorCode.INVALID_BAYS, err.code)
    }

    @Test
    fun negativeBays_returnsInvalidBays() {
        val err = host.classify(-3) as StepResult.Err
        assertEquals(StepErrorCode.INVALID_BAYS, err.code)
    }

    @Test
    fun tenBays_returnsOutOfRange() {
        val err = host.classify(10) as StepResult.Err
        assertEquals(StepErrorCode.OUT_OF_RANGE, err.code)
    }

    @Test
    fun boundaryTwo_belongsToOneTierRange() {
        val model = (host.classify(2) as StepResult.Ok).model
        assertEquals(1, model.lower)
        assertEquals(2, model.upper)
    }

    @Test
    fun nineTier_indexIsFive() {
        val model = (host.classify(9) as StepResult.Ok).model
        assertEquals(5, model.tier.index)
    }

    @Test
    fun standardBays_flagTrue_evenBays_flagFalse() {
        val standard = (host.classify(3) as StepResult.Ok).model
        val merged = (host.classify(4) as StepResult.Ok).model
        assertTrue(standard.isStandard)
        assertTrue(!merged.isStandard)
    }

    @Test
    fun sameInput_twice_resultsEqual() {
        assertEquals(host.classify(6), host.classify(6))
    }

    @Test
    fun result_isNeverNull() {
        assertTrue(host.classify(-9) != null)
    }

    @Test
    fun stats_distributesAcrossTiers() {
        val results = listOf(host.classify(1), host.classify(2), host.classify(5))
        val summary = PlinthStoneStepStats().summarize(results)
        assertEquals(3, summary.valid)
        assertEquals(2, summary.tierCounts[StepTier.ONE])
    }
}
